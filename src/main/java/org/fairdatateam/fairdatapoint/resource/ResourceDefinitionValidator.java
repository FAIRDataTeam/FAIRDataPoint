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
import org.fairdatateam.fairdatapoint.common.error.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.validation.BindException;

import java.util.List;
import java.util.Optional;

import static org.fairdatateam.fairdatapoint.common.util.ValidationUtil.uniquenessValidationFailed;

@Service
@RequiredArgsConstructor
public class ResourceDefinitionValidator {

    private final ResourceDefinitionRepository resourceDefinitionRepository;

    private final ResourceDefinitionCache resourceDefinitionCache;

    public void validate(ResourceDefinition resourceDefinition) throws BindException {
        // Check uniqueness
        final Optional<ResourceDefinition> resourceDefinitionByName =
                resourceDefinitionRepository.findByName(resourceDefinition.getName());
        if (resourceDefinitionByName.isPresent()
                && !resourceDefinitionByName.get().getUuid().equals(resourceDefinition.getUuid())) {
            uniquenessValidationFailed("name", resourceDefinition);
        }
        final Optional<ResourceDefinition> resourceDefinitionByPrefix =
                resourceDefinitionRepository.findByUrlPrefix(resourceDefinition.getUrlPrefix());
        if (resourceDefinitionByPrefix.isPresent()
                && !resourceDefinitionByPrefix.get().getUuid().equals(resourceDefinition.getUuid())) {
            uniquenessValidationFailed("urlPrefix", resourceDefinition);
        }

        // Check urlPrefix validity
        if (!isValidPrefixUrl(resourceDefinition.getUrlPrefix())) {
            throw new ValidationException("URL prefix is not valid");
        }

        // Check existence of connected entities
        for (ContainerDefinition container : resourceDefinition.getChildren()) {
            if (resourceDefinitionCache.getByUuid(container.getResourceDefinitionUuid()) == null) {
                throw new ValidationException("Child doesn't exist");
            }
        }

        // Check existence of dependency cycles
        validateDependencyCycles(resourceDefinition, resourceDefinition.getChildren());
    }

    private void validateDependencyCycles(
            ResourceDefinition resourceDefinition, List<ContainerDefinition> containerDefinitions
    ) {
        for (ContainerDefinition container : containerDefinitions) {
            final String childResourceDefinitionUuid = container.getResourceDefinitionUuid();
            if (resourceDefinition.getUuid().equals(childResourceDefinitionUuid)) {
                throw new ValidationException("Detected dependency cycle through child");
            }

            final ResourceDefinition rdChild = resourceDefinitionCache.getByUuid(childResourceDefinitionUuid);
            if (rdChild.getChildren().isEmpty()) {
                return;
            }
            validateDependencyCycles(resourceDefinition, rdChild.getChildren());
        }
    }

    private boolean isValidPrefixUrl(String urlPrefix) {
        return urlPrefix.matches("[a-zA-Z0-9-_]*");
    }

}
