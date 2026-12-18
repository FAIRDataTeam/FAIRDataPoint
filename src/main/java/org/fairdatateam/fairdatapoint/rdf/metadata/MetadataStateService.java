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
package org.fairdatateam.fairdatapoint.rdf.metadata;

import lombok.RequiredArgsConstructor;
import org.eclipse.rdf4j.model.Value;
import org.fairdatateam.fairdatapoint.rdf.metadata.dto.MetaStateChangeDTO;
import org.fairdatateam.fairdatapoint.rdf.metadata.dto.MetaStateDTO;
import org.fairdatateam.fairdatapoint.common.error.ResourceNotFoundException;
import org.fairdatateam.fairdatapoint.resource.ResourceDefinition;
import org.fairdatateam.fairdatapoint.resource.ContainerDefinition;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.fairdatateam.fairdatapoint.security.CurrentUserProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static java.lang.String.format;
import static org.fairdatateam.fairdatapoint.rdf.RdfUtil.getObjectsBy;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;

@Service
@RequiredArgsConstructor
public class MetadataStateService {

    private static final String MSG_NOT_FOUND = "Metadata info '%s' was not found";

    private final CurrentUserProvider currentUserProvider;

    private final MetadataStateRepository metadataStateRepository;

    private final MetadataStateValidator metadataStateValidator;

    public Metadata get(IRI metadataUri) {
        final Optional<Metadata> oMetadata = metadataStateRepository.findByUri(metadataUri.stringValue());
        if (oMetadata.isEmpty()) {
            throw new ResourceNotFoundException(format(MSG_NOT_FOUND, metadataUri));
        }
        return oMetadata.get();
    }

    public MetaStateDTO getState(IRI metadataUri, Model model, ResourceDefinition definition) {
        // 1. Return null if the user is not logged in
        final boolean userIsAuthenticated = currentUserProvider.getCurrentUser().isPresent();
        if (!userIsAuthenticated) {
            return null;
        }

        // 2. Get metadata info for current
        final Optional<Metadata> oMetadata = metadataStateRepository.findByUri(metadataUri.stringValue());
        if (oMetadata.isEmpty()) {
            throw new ResourceNotFoundException(format(MSG_NOT_FOUND, metadataUri));
        }
        final Metadata metadata = oMetadata.get();

        // 3. Get metadata info for children
        final List<String> childUris = new ArrayList<>();
        for (ContainerDefinition container : definition.getChildren()) {
            final IRI memberRelationUri = i(container.getRelationUri());
            for (Value childUri : getObjectsBy(model, metadataUri, memberRelationUri)) {
                childUris.add(childUri.stringValue());
            }
        }
        final Map<String, MetadataState> children =
                metadataStateRepository.findByUriIn(childUris)
                        .stream()
                        .collect(Collectors.toMap(Metadata::getUri, Metadata::getState));

        // 4. Build response
        return new MetaStateDTO(
                metadata.getState(),
                children
        );
    }

    public void initState(IRI metadataUri) {
        final Metadata metadata = new Metadata(null, metadataUri.stringValue(), MetadataState.DRAFT);
        metadataStateRepository.save(metadata);
    }

    @PreAuthorize("""
            hasPermission(#metadataUri.stringValue(),
            T(org.fairdatateam.fairdatapoint.rdf.metadata.Metadata).getName(), 'WRITE')
            or hasRole('ADMIN')
            """)
    // todo: it makes not sense that we need to provide a DTO at this level, we only care about the actual state
    public void modifyState(IRI metadataUri, MetaStateChangeDTO reqDto) {
        // 1. Get metadata info for current
        final Optional<Metadata> oMetadata = metadataStateRepository.findByUri(metadataUri.stringValue());
        if (oMetadata.isEmpty()) {
            throw new ResourceNotFoundException(format(MSG_NOT_FOUND, metadataUri));
        }
        final Metadata metadata = oMetadata.get();

        // 2. Validate
        // todo: it makes not sense that we need to provide a DTO at this level
        metadataStateValidator.validate(reqDto, metadata);

        // 3. Update
        metadata.setState(reqDto.getCurrent());
        metadataStateRepository.save(metadata);
    }

}
