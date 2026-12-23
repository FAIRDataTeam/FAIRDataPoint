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
package org.fairdatateam.fairdatapoint.acceptance.search;

import org.fairdatateam.fairdatapoint.WebIntegrationTest;
import org.fairdatateam.fairdatapoint.search.dto.SearchQueryDTO;
import org.fairdatateam.fairdatapoint.search.dto.SearchResultDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;

import java.net.URI;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsEqual.equalTo;

@DisplayName("POST /search")
public class List_POST extends WebIntegrationTest {

    private URI url() {
        return URI.create("/search");
    }

    private SearchQueryDTO reqDto(String query) {
        return new SearchQueryDTO(query);
    }

    private void assertDistributionResultCountForUser(String userToken, int expectedCount) {
        // GIVEN: Prepare data
        SearchQueryDTO reqDto = reqDto("distribution");

        // AND: Prepare request for authenticated user (non-admin)
        RequestEntity<SearchQueryDTO> request = RequestEntity
                .post(url())
                .header(HttpHeaders.AUTHORIZATION, userToken)
                .accept(MediaType.APPLICATION_JSON)
                .body(reqDto);
        ParameterizedTypeReference<List<SearchResultDTO>> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<List<SearchResultDTO>> result = client.exchange(request, responseType);

        // THEN
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.OK)));
        assertThat(result.getBody().size(), is(equalTo(expectedCount)));
    }

    @Test
    public void authenticatedUserFindsAllPublishedAndDraftResults() {
        // RdfMetadataMigration creates three distributions: 1 DRAFT, 1 PUBLISHED, and 1 PUBLISHED with DRAFT ancestor
        assertDistributionResultCountForUser(NIKOLA_TOKEN, 3);
    }

    @Test
    public void unauthenticatedUserFindsPublishedResults() {
        // RdfMetadataMigration creates three distributions: 1 DRAFT, 1 PUBLISHED, and 1 PUBLISHED with DRAFT ancestor
        assertDistributionResultCountForUser(null, 1);
    }

}