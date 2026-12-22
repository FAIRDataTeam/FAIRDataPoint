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

import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.fairdatateam.fairdatapoint.BaseIntegrationTest;
import org.fairdatateam.fairdatapoint.migration.triplestore.development.RdfMetadataFixtures;
import org.fairdatateam.fairdatapoint.rdf.RdfRepositoryException;
import org.fairdatateam.fairdatapoint.search.dto.SearchResultDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

import java.util.List;

import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.getTitle;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.hamcrest.core.Is.is;

public class SearchServiceTest extends BaseIntegrationTest {

    @Autowired
    private String persistentUrl;

    @Autowired
    private SearchService searchService;

    @Autowired
    private RdfMetadataFixtures rdfMetadataFixtures;

    // distribution1 and all its ancestors are PUBLISHED (see RdfMetadataMigration)
    private final String publishedResource = "/distribution/distribution-1";

    // distribution2 is a DRAFT
    private final String draftResource = "/distribution/distribution-2";

    // distribution3 and its parent dataset3 are PUBLISHED but its ancestor catalog2 is DRAFT
    private final String publishedResourceWithDraftAncestor = "/distribution/distribution-3";

    private SearchResult searchResultForPublished;

    private SearchResult searchResultForDraft;

    private SearchResult searchResultForPublishedWithDraftAncestor;

    /** returns URL for resource (using a method because persistentUrl is not available before construction) */
    private String urlFor(String resourcePath) {
        return persistentUrl + resourcePath;
    }

    @BeforeEach
    void setup() {
        searchResultForPublished = new SearchResult(
                urlFor(publishedResource), null, null, null, null);
        searchResultForDraft = new SearchResult(
                urlFor(draftResource), null, null, null, null);
        searchResultForPublishedWithDraftAncestor = new SearchResult(
                urlFor(publishedResourceWithDraftAncestor), null, null, null, null);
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

    @Test
    @WithAnonymousUser
    void draftResourcesAreNotProcessedForUnauthenticatedUser() {
        // given mock search results
        final List<SearchResult> searchResults = List.of(
                searchResultForDraft, searchResultForPublished, searchResultForPublishedWithDraftAncestor);

        // when the results are processed
        final List<SearchResultDTO> searchResultDTOS = searchService.processSearchResults(searchResults);

        // then only the result for PUBLISHED resource with PUBLISHED ancestors is
        assertThat(searchResultDTOS.size(), is(equalTo(1)));
        assertThat(searchResultDTOS.getFirst().getUri(), is(equalTo(urlFor(publishedResource))));
    }

    @Test
    @WithMockUser
    void draftResourcesAreProcessedForAuthenticatedUser() {
        // given mock search results
        final List<SearchResult> searchResults = List.of(
                searchResultForDraft, searchResultForPublished, searchResultForPublishedWithDraftAncestor);

        // when the results are processed
        final List<SearchResultDTO> searchResultDTOS = searchService.processSearchResults(searchResults);

        // then all corresponding DTOs are returned
        assertThat(searchResultDTOS.size(), is(equalTo(searchResults.size())));
    }
}
