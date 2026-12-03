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
import org.fairdatateam.fairdatapoint.resource.*;
import org.fairdatateam.fairdatapoint.actuator.AppInfoContributor;
import org.fairdatateam.fairdatapoint.profile.ProfileService;
import org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper;
import org.fairdatateam.fairdatapoint.rdf.vocabulary.DATACITE;
import org.fairdatateam.fairdatapoint.rdf.vocabulary.FDP;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.vocabulary.*;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

import static java.lang.String.format;
import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.*;
import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataSetter.*;
import static org.fairdatateam.fairdatapoint.rdf.RdfUtil.containsObject;
import static org.fairdatateam.fairdatapoint.rdf.RdfUtil.getObjectsBy;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.l;

/**
 * Provides methods that add RDF statements to an in-memory metadata graph, based on the specified resource definition.
 * This is done on-the-fly, so these statements do not come from the triple store.
 */
@Service
@RequiredArgsConstructor
public class MetadataEnhancer {

    // https://springdoc.org/#springdoc-openapi-core-properties
    private final SpringDocConfigProperties springDocConfig;

    private final SwaggerUiConfigProperties swaggerUiConfig;

    private final MetadataProperties metadataProperties;

    private final String persistentUrl;

    private final MetricsMetadataService metricsMetadataService;

    private final ProfileService profileService;

    private final ResourceDefinitionCache resourceDefinitionCache;

    private final ResourceDefinitionService resourceDefinitionService;

    private final AppInfoContributor appInfoContributor;

    /**
     * Does the same as <code>enhance(metadata, uri, resourceDefinition)</code> but replaces the newly generated
     * timestamp values for <code>dcterms:issued</code> and/or <code>fdp-o:metadataIssued</code> by the original values
     * from the triple store (<code>oldMetadata</code>).
     */
    public void enhance(Model metadata, IRI uri, ResourceDefinition resourceDefinition, Model oldMetadata) {
        enhance(metadata, uri, resourceDefinition);

        // Populate with current data from the triple store
        setIssued(metadata, uri, l(getIssued(oldMetadata)));
        if (resourceDefinition.isCatalog()) {
            setMetadataIssued(metadata, uri, l(getMetadataIssued(oldMetadata)));
        }
    }

    /**
     * Adds generic RDF statements for <code>#identifier</code>, <code>#accessRights</code>, <code>#publisher</code>,
     * <code>rdfs:label</code>, <code>dcterms:language</code>, <code>dcterms:license</code>, metrics
     * <code>SIO_000332</code> (is about) and <code>SIO_000628</code> (refers to), and the timestamps
     * <code>fdp-o:metadataIssued/Modified</code> and <code>dcterms:issued/modified</code>.
     * Also adds RDF type statements based on the specified resource definition (<code>rdf:type</code>, a.k.a.
     * <code>a</code>).
     */
    public void enhance(Model metadata, IRI uri, ResourceDefinition resourceDefinition) {
        // Add RDF Type
        final List<IRI> targetClassUris = resourceDefinitionService
                .getTargetClassUris(resourceDefinition)
                .stream()
                .map(ValueFactoryHelper::i)
                .filter(Objects::nonNull)
                .toList();
        setRdfTypes(metadata, uri, targetClassUris);

        // Add #identifier
        final IRI identifierUri = i(uri.stringValue() + "#identifier");
        final Identifier identifier = new Identifier(identifierUri, DATACITE.IDENTIFIER, l(uri));
        setMetadataIdentifier(metadata, uri, identifier);

        // Add label equal to title
        if (containsObject(metadata, uri.stringValue(), DCTERMS.TITLE.stringValue())) {
            setLabel(metadata, uri, getTitle(metadata));
        }

        // Add default language
        if (!containsObject(metadata, uri.stringValue(), DCTERMS.LANGUAGE.stringValue())
                && !metadataProperties.language().isEmpty()) {
            setLanguage(metadata, uri, i(metadataProperties.language()));
        }

        // Add default license
        if (!containsObject(metadata, uri.stringValue(), DCTERMS.LICENSE.stringValue())) {
            setLicense(metadata, uri, i(metadataProperties.license()));
        }

        // Add access rights
        if (!containsObject(metadata, uri.stringValue(), DCTERMS.ACCESS_RIGHTS.stringValue())
                && !metadataProperties.accessRightsDescription().isEmpty()
        ) {
            final IRI arIri = i(uri.stringValue() + "#accessRights");
            setAccessRights(metadata, uri, arIri, metadataProperties.accessRightsDescription());
        }

        // Add FAIR metrics
        setMetrics(metadata, uri, metricsMetadataService.generateMetrics(uri));

        // Add timestamps
        final OffsetDateTime timestamp = OffsetDateTime.now();
        setIssued(metadata, uri, l(timestamp));
        setModified(metadata, uri, l(timestamp));
        if (resourceDefinition.isCatalog()) {
            setMetadataIssued(metadata, uri, l(timestamp));
            setMetadataModified(metadata, uri, l(timestamp));
        }
    }

    /**
     * Adds RDF statements describing an LDP direct container and its contained resources for each of the specified
     * resource definition's children: <code>ldp:DirectContainer</code>, <code>ldp:membershipResource</code>,
     * <code>ldp:hasMemberRelation</code>, <code>ldp:contains</code>, and a <code>dcterms:title</code>
     */
    public void enhanceWithLinks(
            IRI entityUri, Model entity, ResourceDefinition resourceDefinition, String baseUrl, Model resultRdf
    ) {
        for (ContainerDefinition container : resourceDefinition.getChildren()) {
            // construct container URL based on the prefix from the specified resource definition
            final ResourceDefinition childResourceDefinition = resourceDefinitionCache
                    .getByUuid(container.getResourceDefinitionUuid());
            final IRI containerUrl = i(format("%s/%s/", baseUrl, childResourceDefinition.getUrlPrefix()));
            // add LDP Direct Container statements
            resultRdf.add(containerUrl, RDF.TYPE, LDP.DIRECT_CONTAINER);
            resultRdf.add(containerUrl, LDP.MEMBERSHIP_RESOURCE, entityUri);
            resultRdf.add(containerUrl, LDP.HAS_MEMBER_RELATION, i(container.getRelationUri()));
            for (Value childUri : getObjectsBy(entity, entityUri, i(container.getRelationUri()))) {
                resultRdf.add(containerUrl, LDP.CONTAINS, i(childUri.stringValue()));
            }
            // add title
            resultRdf.add(containerUrl, DCTERMS.TITLE, l(container.getListView().getTitle()));
        }
    }

    /**
     * Adds RDF statements describing the profile for the specified resource definition
     * (<code>dcterms:conformsTo</code> and <code>rdfs:label</code>).
     * If the specified resource definition represents the FDP itself (root), also adds statements for
     * <code>fdp-o:fdpSoftwareVersion</code>, <code>dcat:endpointURL</code>, and <code>dcat:endpointDescription</code>.
     */
    public void enhanceWithResourceDefinition(IRI entityUri, ResourceDefinition resourceDefinition, Model resultRdf) {
        resultRdf.add(entityUri, DCTERMS.CONFORMS_TO, profileService.getProfileUri(resourceDefinition));
        resultRdf.add(profileService.getProfileUri(resourceDefinition), RDFS.LABEL,
                l(format("%s Profile", resourceDefinition.getName())));
        if (resourceDefinition.isRoot()) {
            resultRdf.add(entityUri, FDP.FDPSOFTWAREVERSION, l(format("FDP:%s", appInfoContributor.getFdpVersion())));
            resultRdf.add(entityUri, DCAT.ENDPOINT_URL, i(persistentUrl));
            // add dcat:endpointDescription statements for api-docs path and swagger-ui path from config
            List.of(springDocConfig.getApiDocs().getPath(), swaggerUiConfig.getPath()).forEach(
                    path -> resultRdf.add(entityUri, DCAT.ENDPOINT_DESCRIPTION, i(persistentUrl + path)));
        }
    }

}
