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
package org.fairdatateam.fairdatapoint.search;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.fairdatateam.fairdatapoint.BaseIntegrationTest;
import org.fairdatateam.fairdatapoint.common.util.KnownUUIDs;
import org.fairdatateam.fairdatapoint.migration.triplestore.development.RdfMetadataFixtures;
import org.fairdatateam.fairdatapoint.rdf.RdfRepositoryException;
import org.fairdatateam.fairdatapoint.rdf.metadata.Metadata;
import org.fairdatateam.fairdatapoint.rdf.metadata.MetadataRdfRepository;
import org.fairdatateam.fairdatapoint.rdf.metadata.MetadataState;
import org.fairdatateam.fairdatapoint.rdf.metadata.MetadataStateRepository;
import org.fairdatateam.fairdatapoint.search.dto.SearchResultDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.getTitle;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.s;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

@Slf4j
public class SearchServiceTest extends BaseIntegrationTest {

    @Autowired
    private String persistentUrl;

    @Autowired
    private SearchService searchService;

    @Autowired
    private RdfMetadataFixtures rdfMetadataFixtures;

    @Autowired
    private MetadataRdfRepository metadataRdfRepository;

    @Autowired
    private MetadataStateRepository metadataStateRepository;

    // distribution1 and all its ancestors are PUBLISHED (see RdfMetadataMigration)
    private final String publishedResource = "/distribution/distribution-1";

    // distribution2 is a DRAFT
    private final String draftResource = "/distribution/distribution-2";

    // distribution3 and its parent dataset3 are PUBLISHED but its ancestor catalog2 is DRAFT
    private final String publishedResourceWithDraftAncestor = "/distribution/distribution-3";

    /** returns URL for resource (using a method because persistentUrl is not available before construction) */
    private String urlFor(String resourcePath) {
        return persistentUrl + resourcePath;
    }

    @Test
    public void findByLiteralWorks() throws RdfRepositoryException {
        // given
        final Model catalog1 = rdfMetadataFixtures.catalog1(persistentUrl, i(persistentUrl));
        final Literal title = getTitle(catalog1);

        // when
        List<SearchResult> result = searchService.findByLiteral(title);

        // then
        assertThat(result.size(), is(greaterThan(0)));
    }

    @Test
    public void findByFilterPredicateWorks() throws RdfRepositoryException {
        // given
        // (value from SettingsFixtures.SEARCH_FILTER_TYPE is private)
        final String predicate = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type";

        // when
        final List<SearchFilterValue> result = searchService.findByFilterPredicate(i(predicate));

        // then
        assertThat(result.size(), is(greaterThan(0)));
    }

    /** Calls processSearchResults() on mock search results and returns the URIs extracted from the resulting DTOs */
    private List<String> processedSearchResultUris() {
        // create search results for a DRAFT resource and PUBLISHED resources with either PUBLIC or DRAFT ancestors
        final List<SearchResult> searchResults = List.of(
                new SearchResult(urlFor(publishedResource), null, null, null, null),
                new SearchResult(urlFor(draftResource), null, null, null, null),
                new SearchResult(urlFor(publishedResourceWithDraftAncestor), null, null, null, null)
        );
        // process the search results
        final List<SearchResultDTO> searchResultDTOS = searchService.processSearchResults(searchResults);
        // return only the URIs
        return searchResultDTOS.stream().map(SearchResultDTO::getUri).toList();
    }

    @Test
    @WithAnonymousUser
    void draftResourcesAreNotProcessedForUnauthenticatedUser() {
        // only the search result for the PUBLISHED resource with PUBLISHED ancestors is included
        assertThat(processedSearchResultUris(), containsInAnyOrder(urlFor(publishedResource)));
    }

    @Test
    @WithMockUser(username = KnownUUIDs.USER_NIKOLA_UUID)
    void draftResourcesAreProcessedForAuthenticatedUser() {
        // all search results are included
        assertThat(processedSearchResultUris(), containsInAnyOrder(
                urlFor(publishedResource), urlFor(draftResource), urlFor(publishedResourceWithDraftAncestor)));
    }

    // generated by LLM
    @Test
    @WithAnonymousUser
    public void processSearchResultsHandlesLargeInput() throws Exception {
        // we only consider the unauthenticated user because that represents the worst case

        // given
        final Duration allowableDuration = Duration.ofSeconds(1);
        final int uniqueUriCount = 5000;
        final int searchResultCount = 10_000;
        // Isolate persisted fixtures so cleanup cannot remove metadata from other tests.
        final String resourceUriBase = urlFor("/test/search-performance/" + UUID.randomUUID());
        // create n mock resource URIs with corresponding PUBLISHED states
        final List<String> resourceUris = IntStream.range(0, uniqueUriCount)
                .mapToObj(index -> resourceUriBase + "/" + index)
                .toList();
        final List<Metadata> metadataStates = resourceUris.stream()
                .map(uri -> new Metadata(null, uri, MetadataState.PUBLISHED))
                .toList();

        try {
            // save the states to mongodb
            metadataStateRepository.saveAll(metadataStates);
            // for each mock resource URI created above, add an RDF statement to the triple store that makes it a child
            // of one of the distributions from the fixtures
            for (int index = 0; index < uniqueUriCount; index++) {
                // Published children exercise a fully published chain, a draft parent, and a draft ancestor.
                final String parentResource = switch (index % 3) {
                    case 0 -> publishedResource;
                    case 1 -> draftResource;
                    default -> publishedResourceWithDraftAncestor;
                };
                // save parent relations to triple store (the resources from RdfMetadataMigration are already in place)
                metadataRdfRepository.save(
                        List.of(s(i(resourceUris.get(index)), DCTERMS.IS_PART_OF, i(urlFor(parentResource)))),
                        i(resourceUris.get(index))
                );
            }
            // Repeated rows test grouping while distinct URIs require separate visibility checks.
            final List<SearchResult> results = IntStream.range(0, searchResultCount)
                    .mapToObj(index -> new SearchResult(
                            resourceUris.get(index % uniqueUriCount),
                            "http://www.w3.org/2000/01/rdf-schema#Resource",
                            "title",
                            "",
                            null
                    ))
                    .toList();

            // when
            // Measure processing time separately from test resource creation and cleanup.
            final long startTime = System.nanoTime();
            // Abort if time exceeds the allowable limit. The preemptive timeout runs processSearchResults in a separate
            // thread without the spring security context, so that is equivalent to an unauthenticated user here.
            final List<SearchResultDTO> searchResultDTOS = assertTimeoutPreemptively(allowableDuration,
                    () -> searchService.processSearchResults(results));
            final long elapsedTime = System.nanoTime() - startTime;
            log.info(
                    "Processed {} search results ({} unique resources) for unauthenticated user in {} milliseconds",
                    results.size(),
                    uniqueUriCount,
                    TimeUnit.NANOSECONDS.toMillis(elapsedTime)
            );

            // then
            // Unauthenticated users can see a child only when every resource in its parent chain is published.
            // Thus, only the URIs for case 0 (publishedResource) are expected here.
            final List<String> expectedUris = IntStream.range(0, uniqueUriCount)
                    .filter(index -> index % 3 == 0)
                    .mapToObj(resourceUris::get)
                    .toList();
            assertThat(searchResultDTOS.stream().map(SearchResultDTO::getUri).toList(), is(expectedUris));
        }
        finally {
            // clean up triple store
            for (String resourceUri : resourceUris) {
                metadataRdfRepository.removeNamedGraph(i(resourceUri));
            }
            // clean up mongodb
            final List<Metadata> createdMetadata = metadataStateRepository.findByUriIn(resourceUris);
            if (!createdMetadata.isEmpty()) {
                metadataStateRepository.deleteAll(createdMetadata);
            }
        }
    }

}
