/**
 * The MIT License
 * Copyright © 2017 FAIR Data Team
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.fairdatateam.fairdatapoint.resource;

import lombok.RequiredArgsConstructor;
import org.fairdatateam.fairdatapoint.resource.dto.ResourceDefinitionChangeDTO;
import org.fairdatateam.fairdatapoint.resource.dto.ResourceDefinitionDTO;
import org.fairdatateam.fairdatapoint.common.error.ResourceNotFoundException;
import org.fairdatateam.fairdatapoint.security.membership.MembershipService;
import org.fairdatateam.fairdatapoint.openapi.OpenApiService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.validation.BindException;

import java.util.*;
import java.util.stream.Collectors;

import static java.lang.String.format;

@Service
@RequiredArgsConstructor
public class ResourceDefinitionService {

    @Qualifier("persistentUrl")
    private final String persistentUrl;

    private final ResourceDefinitionRepository resourceDefinitionRepository;

    private final ResourceDefinitionValidator resourceDefinitionValidator;

    private final ResourceDefinitionMapper resourceDefinitionMapper;

    private final ResourceDefinitionCache resourceDefinitionCache;

    private final ResourceDefinitionTargetClassesCache targetClassesCache;

    private final MembershipService membershipService;

    private final OpenApiService openApiService;

    public ResourceDefinitionDTO toDTO(ResourceDefinition definition) {
        return resourceDefinitionMapper.toDTO(definition, getTargetClassUris(definition));
    }

    public List<ResourceDefinitionDTO> getAll() {
        return resourceDefinitionRepository
                .findAll()
                .stream()
                .map(this::toDTO)
                .toList();
    }

    public Optional<ResourceDefinition> getByUuid(String uuid) {
        return resourceDefinitionRepository.findByUuid(uuid);
    }

    public Optional<ResourceDefinitionDTO> getDTOByUuid(String uuid) {
        return getByUuid(uuid).map(this::toDTO);
    }

    public ResourceDefinition getByUrl(String url) {
        final String[] parts = url.replace(persistentUrl, "").split("/");
        // Repository
        String parentPrefix = "";
        if (parts.length > 1 && parts[0].isEmpty()) {
            // Other prefix (first empty caused by leading /)
            parentPrefix = parts[1];
        }
        else if (parts.length > 0) {
            // Other prefix
            parentPrefix = parts[0];
        }
        return getByUrlPrefix(parentPrefix);
    }

    public ResourceDefinition getByUrlPrefix(String urlPrefix) {
        final Optional<ResourceDefinition> definition = resourceDefinitionRepository.findByUrlPrefix(urlPrefix);
        if (definition.isEmpty()) {
            throw new ResourceNotFoundException(
                    format("Resource with provided uri prefix ('%s') is not defined", urlPrefix)
            );
        }
        return definition.get();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public ResourceDefinitionDTO create(ResourceDefinitionChangeDTO reqDto) throws BindException {
        final String uuid = UUID.randomUUID().toString();
        final ResourceDefinition definition = resourceDefinitionMapper.fromChangeDTO(reqDto, uuid);

        // TODO: check if schemas exist

        resourceDefinitionValidator.validate(definition);
        resourceDefinitionRepository.save(definition);
        resourceDefinitionCache.computeCache();
        targetClassesCache.computeCache();

        membershipService.addToMembership(definition);
        openApiService.updateGenericPaths(definition);
        return toDTO(definition);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Optional<ResourceDefinitionDTO> update(String uuid, ResourceDefinitionChangeDTO reqDto)
            throws BindException {
        final Optional<ResourceDefinition> optionalDefinition = resourceDefinitionRepository.findByUuid(uuid);
        if (optionalDefinition.isEmpty()) {
            return Optional.empty();
        }
        final ResourceDefinition definition = optionalDefinition.get();
        final ResourceDefinition updatedDefinition =
                resourceDefinitionMapper.fromChangeDTO(reqDto, definition.getUuid());
        updatedDefinition.setId(definition.getId());

        // TODO: check if schemas exist

        resourceDefinitionValidator.validate(updatedDefinition);
        resourceDefinitionRepository.save(updatedDefinition);
        resourceDefinitionCache.computeCache();
        targetClassesCache.computeCache();
        openApiService.updateGenericPaths(updatedDefinition);
        return Optional.of(updatedDefinition).map(this::toDTO);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public boolean deleteByUuid(String uuid) {
        // 1. Get resource definition
        final Optional<ResourceDefinition> optionalResourceDefinition = resourceDefinitionRepository.findByUuid(uuid);
        if (optionalResourceDefinition.isEmpty()) {
            return false;
        }
        final ResourceDefinition resourceDefinition = optionalResourceDefinition.get();

        // 2. Delete from parent resource definitions
        // todo: this gets the definitions from cache, then loops over them and retrieves the actual definition from
        //  mongodb in the loop and modifies that... looks to me like we could skip the cache completely
        final Set<ResourceDefinition> cachedParentDefinitions = resourceDefinitionCache
                .getParentsByUuid(resourceDefinition.getUuid());
        cachedParentDefinitions.forEach(cachedDefinition -> {
            final ResourceDefinition parentDefinition = resourceDefinitionRepository
                    .findByUuid(cachedDefinition.getUuid()).orElseThrow();
            parentDefinition.setChildren(
                    parentDefinition.getChildren()
                            .stream()
                            .filter(container -> {
                                return !container.getResourceDefinitionUuid().equals(resourceDefinition.getUuid());
                            })
                            .collect(Collectors.toList())
            );
            resourceDefinitionRepository.save(parentDefinition);
        });

        // 3. Delete resource definition
        resourceDefinitionRepository.delete(resourceDefinition);

        // 4. Delete entity from membership
        membershipService.removeFromMembership(resourceDefinition);

        // 5. Recompute cache
        resourceDefinitionCache.computeCache();
        targetClassesCache.computeCache();

        // 6. Delete from OpenAPI docs
        openApiService.removeGenericPaths(resourceDefinition);
        return true;
    }

    public List<String> getTargetClassUris(ResourceDefinition resourceDefinition) {
        final List<String> result = targetClassesCache.getByUuid(resourceDefinition.getUuid());
        if (result == null) {
            targetClassesCache.computeCache();
            return targetClassesCache.getByUuid(resourceDefinition.getUuid());
        }
        return result;
    }
}
