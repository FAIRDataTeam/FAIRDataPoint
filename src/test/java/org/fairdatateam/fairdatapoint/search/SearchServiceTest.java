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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithAnonymousUser;

import java.util.List;

import static org.fairdatateam.fairdatapoint.rdf.metadata.MetadataGetter.getTitle;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.core.Is.is;

public class SearchServiceTest extends BaseIntegrationTest {

    @Autowired
    private String persistentUrl;

    @Autowired
    private SearchService searchService;

    @Autowired
    private RdfMetadataFixtures rdfMetadataFixtures;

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
    void processSearchResultsIgnoresResourcesWithDraftParentsIfUnauthenticated() {
        // given search results for a PUBLISHED resource with DRAFT parents (distribution3 in RdfMetadataMigration)
        final String distribution3Uri = persistentUrl + "/distribution/distribution-3";
        final List<SearchResult> searchResults = List.of(
                new SearchResult(distribution3Uri, null, null, null, null));

        // when the results are processed
        final List<SearchResultDTO> dtos = searchService.processSearchResults(searchResults);

        // then no results are returned
        assertThat(dtos, is(empty()));
    }

}
