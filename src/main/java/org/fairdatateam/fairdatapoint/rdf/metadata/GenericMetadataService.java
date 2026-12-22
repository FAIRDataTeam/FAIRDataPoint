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
import lombok.extern.slf4j.Slf4j;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.vocabulary.DCAT;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.fairdatateam.fairdatapoint.common.error.ForbiddenException;
import org.fairdatateam.fairdatapoint.common.error.ResourceNotFoundException;
import org.fairdatateam.fairdatapoint.common.error.ValidationException;
import org.fairdatateam.fairdatapoint.rdf.RdfRepositoryException;
import org.fairdatateam.fairdatapoint.rdf.vocabulary.FDP;
import org.fairdatateam.fairdatapoint.resource.*;
import org.fairdatateam.fairdatapoint.security.CurrentUserProvider;
import org.fairdatateam.fairdatapoint.security.membership.MemberService;
import org.fairdatateam.fairdatapoint.user.User;
import org.fairdatateam.fairdatapoint.user.UserRole;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.acls.domain.BasePermission;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static java.lang.String.format;
import static org.fairdatateam.fairdatapoint.common.util.ThrowingFunction.suppress;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.*;
import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.getChildren;
import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.getParent;
import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataSetter.setThemeTaxonomies;

@Slf4j
@Service
@RequiredArgsConstructor
public class GenericMetadataService implements MetadataService {

    private static final String MSG_ERROR_DRAFT_FORBIDDEN = "You are not allowed to view this record in state DRAFT";

    private final CurrentUserProvider currentUserProvider;

    private final MemberService memberService;

    private final MetadataEnhancer metadataEnhancer;

    private final MetadataRdfRepository metadataRdfRepository;

    private final MetadataStateService metadataStateService;

    private final MetadataValidator metadataValidator;

    private final ResourceDefinitionCache resourceDefinitionCache;

    private final ResourceDefinitionService resourceDefinitionService;

    @Override
    public Model create(
            Model resourceMetadata, IRI resourceUri, ResourceDefinition resourceDefinition
    ) throws MetadataServiceException {
        if (!resourceDefinition.isRoot()) {
            // 1. Check permissions
            final String parentUri = Optional.ofNullable(getParent(resourceMetadata))
                    .orElseThrow(() -> new ValidationException("Metadata has no parent")).stringValue();
            if (!(getMemberService().checkPermission(parentUri, Metadata.class, BasePermission.CREATE)
                    || getMemberService().checkRole(UserRole.ADMIN))) {
                throw new ForbiddenException("You are not allowed to create a new entry");
            }
        }

        // 2. Store
        try {
            metadataValidator.validate(resourceMetadata, resourceUri, resourceDefinition);
            metadataEnhancer.enhance(resourceMetadata, resourceUri, resourceDefinition);
            metadataRdfRepository.save(new ArrayList<>(resourceMetadata), resourceUri);
            updateParentChain(resourceMetadata, resourceUri, resourceDefinition);
            addPermissions(resourceUri);
            addState(resourceUri);
            return resourceMetadata;
        }
        catch (RdfRepositoryException exception) {
            throw new MetadataServiceException(exception.getMessage());
        }
    }

    @Override
    public Model read(IRI uri) throws MetadataServiceException, ResourceNotFoundException {
        try {
            // 1. Get metadata
            final List<Statement> statements = metadataRdfRepository.find(uri);
            if (statements.isEmpty()) {
                throw new ResourceNotFoundException(
                        format("No metadata found for the uri '%s'", uri)
                );
            }

            // 2. Convert to model
            final Model metadata = new LinkedHashModel();
            metadata.addAll(statements);
            return metadata;
        }
        catch (RdfRepositoryException exception) {
            throw new MetadataServiceException(exception.getMessage());
        }
    }

    @Override
    public List<Model> read(List<IRI> uris) {
        return uris
                .stream()
                .map(suppress(this::read))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    @PreAuthorize("""
            hasPermission(#resourceUri.stringValue(),
            T(org.fairdatateam.fairdatapoint.rdf.metadata.Metadata).getName(), 'WRITE')
            or hasRole('ADMIN')
            """)
    public Model update(
            Model resourceMetadata, IRI resourceUri, ResourceDefinition resourceDefinition, boolean validate
    ) throws MetadataServiceException {
        try {
            if (validate) {
                metadataValidator.validate(resourceMetadata, resourceUri, resourceDefinition);
            }
            final Model oldResourceMetadata = read(resourceUri);
            metadataEnhancer.enhance(resourceMetadata, resourceUri, resourceDefinition, oldResourceMetadata);
            metadataRdfRepository.removeNamedGraph(resourceUri);
            metadataRdfRepository.save(new ArrayList<>(resourceMetadata), resourceUri);
            updateParentChain(resourceMetadata, resourceUri, resourceDefinition);
            return resourceMetadata;
        }
        catch (RdfRepositoryException | MetadataServiceException exception) {
            throw new MetadataServiceException(exception.getMessage());
        }
    }

    /**
     * Recursively deletes the specified resource and all its descendants from the triple store. This is done by
     * drilling down to each leaf, removing the link from that leaf's parent and then deleting the leaf itself.
     */
    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(IRI resourceUri, ResourceDefinition resourceDefinition) throws MetadataServiceException {
        try {
            final Model resourceMetadata = read(resourceUri);

            // Recursive case

            // Delete all children. Several child entries may share a relation (e.g. dcat:dataset
            // for Datasets and for a resource type whose schema extends Dataset), and getChildren()
            // selects by relation only. So the same child can be reached more than once, and via
            // the entry for a different resource definition. Delete each child once, with its own
            // resource definition; deleting it twice used to fail and leave the parent undeletable.
            // A link to a child that no longer exists (e.g. left behind by such a failed delete)
            // is skipped: there is nothing left to delete, and the link goes with the parent.
            final Set<IRI> deletedChildren = new HashSet<>();
            for (ContainerDefinition container : resourceDefinition.getChildren()) {
                final String uuid = container.getResourceDefinitionUuid();
                final ResourceDefinition childDefinition = resourceDefinitionCache.getByUuid(uuid);
                if (childDefinition != null) {
                    final List<IRI> childUris = getChildren(resourceMetadata, i(container.getRelationUri()));
                    for (IRI childUri : childUris) {
                        if (deletedChildren.add(childUri) && exists(childUri)) {
                            // recursive call
                            delete(childUri, resolveChildDefinition(resourceDefinition, childUri, childDefinition));
                        }
                    }
                }
            }

            // Base case

            // Remove the member-relation statement that points from the parent to the current resource
            // todo: clean up
            final Set<ResourceDefinition> parentDefinitions = resourceDefinitionCache
                    .getParentsByUuid(resourceDefinition.getUuid());
            for (ResourceDefinition parentDefinition : parentDefinitions) {
                // identify the parent via dcterms:isPartOf
                final IRI parentUri = getParent(resourceMetadata);
                final Model parentMetadata = read(parentUri);
                for (ContainerDefinition container : parentDefinition.getChildren()) {
                    if (container.getResourceDefinitionUuid().equals(resourceDefinition.getUuid())) {
                        parentMetadata.remove(null, i(container.getRelationUri()), resourceUri);
                        update(parentMetadata, parentUri, parentDefinition, false);
                    }
                }
            }

            // Remove the named graph that represents the current resource
            metadataRdfRepository.removeNamedGraph(resourceUri);
        }
        catch (RdfRepositoryException | MetadataServiceException exception) {
            throw new MetadataServiceException(exception.getMessage());
        }
    }

    /**
     * Returns true if the specified resource URI exists in the triple store.
     */
    private boolean exists(IRI resourceUri) {
        try {
            read(resourceUri);
            return true;
        }
        catch (ResourceNotFoundException exception) {
            return false;
        }
        catch (MetadataServiceException exception) {
            // Not a missing record: let delete() run and report the real problem
            return true;
        }
    }

    /**
     * Finds the resource definition of a child that is about to be deleted. The child's own
     * definition (from its URL prefix) is used if it is one of the parent's child definitions;
     * otherwise the definition of the child entry that reached it.
     */
    private ResourceDefinition resolveChildDefinition(
            ResourceDefinition parentDefinition, IRI childUri, ResourceDefinition childDefinitionFallback
    ) {
        try {
            final ResourceDefinition childDefinition = resourceDefinitionService.getByUrl(childUri.stringValue());
            final boolean isChildOfParent = parentDefinition.getChildren().stream().anyMatch(
                    container -> container.getResourceDefinitionUuid().equals(childDefinition.getUuid())
            );
            return isChildOfParent ? childDefinition : childDefinitionFallback;
        }
        catch (ResourceNotFoundException exception) {
            return childDefinitionFallback;
        }
    }

    /**
     * Updates the specified resource metadata with themes obtained from any datasets it contains.
     */
    public void annotateWithDatasetThemes(Model resourceMetadata, IRI resourceUri) throws RdfRepositoryException {
        // Strictly speaking there is no need to check if the resourceUri actually represents a dcat:Catalog,
        // because the underlying SPARQL query simply returns empty if it does not (assuming the RDF properly observes
        // the domain of dcat:dataset). Nevertheless, we do check if it is a catalog, to limit the number of SPARQL
        // queries and the number of corresponding cache keys.
        if (resourceMetadata.contains(resourceUri, RDF.TYPE, DCAT.CATALOG)) {
            final List<IRI> themes = metadataRdfRepository.getDatasetThemesForCatalog(resourceUri);
            // todo: themes instead of themeTaxonomies (#1033)
            setThemeTaxonomies(resourceMetadata, resourceUri, themes);
        }
    }

    /**
     * Recursively adds RDF statements linking the parent to the specified resource using the member relation from the
     * corresponding container definition. The parent is specified by {@code dcterms:isPartOf} in the resource metadata.
     * This also recursively updates the {@code metadataModified} timestamp throughout the chain of parent resources,
     * all the way up to the root FDP, to show that a resource has been created or updated somewhere in the FDP.
     */
    protected void updateParentChain(
            Model resourceMetadata, IRI resourceUri, ResourceDefinition resourceDefinition
    ) throws MetadataServiceException {
        final IRI parentUri = getParent(resourceMetadata);
        if (parentUri != null) {
            final ResourceDefinition parentDefinition = resourceDefinitionService.getByUrl(parentUri.toString());
            if (parentDefinition != null) {
                // recursive case
                try {
                    // create statements linking parent to child using the member relation from the container definition
                    // todo: this is really only necessary for the initial call, so should not be recursive
                    //  (only the timestamp update must be recursive because it needs to propagated up the parent chain)
                    final List<Statement> statements = new ArrayList<>();
                    for (ContainerDefinition container : parentDefinition.getChildren()) {
                        if (container.getResourceDefinitionUuid().equals(resourceDefinition.getUuid())) {
                            statements.add(s(parentUri, i(container.getRelationUri()), resourceUri));
                        }
                    }
                    // update modified timestamp
                    statements.add(s(parentUri, FDP.METADATAMODIFIED, l(OffsetDateTime.now())));
                    metadataRdfRepository.removeStatement(parentUri, FDP.METADATAMODIFIED, null, parentUri);
                    // save to triple store
                    metadataRdfRepository.save(statements, parentUri);
                }
                catch (RdfRepositoryException exception) {
                    throw new MetadataServiceException("Problem with updating parent timestamp");
                }
                // recursion
                final Model parentMetadata = read(parentUri);
                updateParentChain(parentMetadata, parentUri, parentDefinition);
            }
        }
        // base case (root fdp has no parent)
    }

    private void addPermissions(IRI uri) {
        final Optional<User> user = currentUserProvider.getCurrentUser();
        if (user.isEmpty()) {
            return;
        }
        memberService.createOwner(uri.stringValue(), Metadata.class, user.get().getUuid());
    }

    private void addState(IRI uri) {
        metadataStateService.initState(uri);
    }

    protected MemberService getMemberService() {
        return memberService;
    }

    /** Returns true if the resource and all its ancestors are in the PUBLISHED state. Recursive. */
    private boolean resourceIsPublished(IRI resourceUri) {
        // short circuit if current resource is not public
        if (!metadataStateService.get(resourceUri).getState().equals(MetadataState.PUBLISHED)) {
            return false;
        }
        // at this point the current resource is public, but we need to check if ancestors are public too
        Value parent = null;
        try {
            parent = getParent(read(resourceUri), resourceUri);
        }
        catch (MetadataServiceException exception) {
            log.warn("read() failed to find resource {} in triple store", resourceUri);
        }
        // base case: resource has no parent, recursive case: check if parent is published
        return !(parent instanceof IRI parentUri) || resourceIsPublished(parentUri);
    }

    /**
     * Evaluates resource visibility depending on the resource publication state and user authentication state.
     * DRAFT resources are only visible for authenticated users, PUBLISHED resources are always visible.
     */
    public boolean userCanSeeResource(IRI resourceUri, boolean userIsAuthenticated) {
        return userIsAuthenticated || resourceIsPublished(resourceUri);
    }

    /**
     * Raises an exception if the user is not allowed to see the specified resource.
     * This is handled by the ExceptionControllerAdvice class, which then returns HTTP status 403 FORBIDDEN.
     */
    public void abortIfUserCannotAccessResource(IRI resourceUri, boolean userIsAuthenticated) {
        if (!userCanSeeResource(resourceUri, userIsAuthenticated)) {
            throw new ForbiddenException(MSG_ERROR_DRAFT_FORBIDDEN);
        }
    }

    /** Raises an exception if the current user is not allowed to see the specified resource. */
    public void abortIfUserCannotAccessResource(IRI resourceUri) {
        abortIfUserCannotAccessResource(resourceUri, currentUserProvider.isAuthenticated());
    }
}
