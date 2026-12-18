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
package org.fairdatateam.fairdatapoint.acceptance.metadata.dataset;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.fairdatateam.fairdatapoint.migration.mongodb.development.MetadataFixtures;
import org.fairdatateam.fairdatapoint.rdf.metadata.Metadata;
import org.fairdatateam.fairdatapoint.rdf.metadata.MetadataState;
import org.fairdatateam.fairdatapoint.rdf.metadata.MetadataStateRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.fairdatateam.fairdatapoint.WebIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;

import java.io.StringReader;
import java.net.URI;

import static java.lang.String.format;
import static org.fairdatateam.fairdatapoint.acceptance.common.NotFoundTest.createUserNotFoundTestGetRDF;
import static org.fairdatateam.fairdatapoint.common.util.ValueFactoryHelper.i;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsEqual.equalTo;

@DisplayName("GET /dataset/:datasetId/expanded")
public class Detail_Expanded_GET extends WebIntegrationTest {

    @Autowired
    private MetadataFixtures metadataFixtures;

    @Autowired
    private MetadataStateRepository metadataStateRepository;

    /**
     * Puts the parent of dataset-1 (catalog-1) in state DRAFT, while dataset-1 itself stays PUBLISHED.
     */
    private String makeParentOfDataset1Draft() {
        final String catalogUri = metadataFixtures.catalog1().getUri();
        final Metadata catalog = metadataStateRepository.findByUri(catalogUri).orElseThrow();
        catalog.setState(MetadataState.DRAFT);
        metadataStateRepository.save(catalog);
        return catalogUri;
    }

    private Model parseTurtle(String body) throws Exception {
        return Rio.parse(new StringReader(body), "", RDFFormat.TURTLE);
    }

    private URI url(String id) {
        return URI.create(format("/dataset/%s/expanded", id));
    }

    @Test
    @DisplayName("HTTP 200: Published")
    public void res200() {
        // GIVEN:
        RequestEntity<Void> request = RequestEntity
                .get(url("dataset-1"))
                .header(HttpHeaders.ACCEPT, "text/turtle")
                .build();
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<String> result = client.exchange(request, responseType);

        // THEN:
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.OK)));
    }

    @Test
    @DisplayName("HTTP 200: Draft (User is logged in)")
    public void res200_draft() {
        // GIVEN:
        RequestEntity<Void> request = RequestEntity
                .get(url("dataset-2"))
                .header(HttpHeaders.AUTHORIZATION, ALBERT_TOKEN)
                .header(HttpHeaders.ACCEPT, "text/turtle")
                .build();
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<String> result = client.exchange(request, responseType);

        // THEN:
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.OK)));
    }

    @Test
    @DisplayName("HTTP 403: Draft (User is not logged in)")
    public void res403_draft() {
        // GIVEN:
        RequestEntity<Void> request = RequestEntity
                .get(url("dataset-2"))
                .header(HttpHeaders.ACCEPT, "text/turtle")
                .build();
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<String> result = client.exchange(request, responseType);

        // THEN:
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.FORBIDDEN)));
        assertThat(result.getBody(), is(equalTo("You are not allowed to view this record in state DRAFT")));
    }

    @Test
    @DisplayName("HTTP 200: Draft parent (User is logged in) is included")
    public void res200_draftParent_loggedIn() throws Exception {
        // GIVEN: dataset-1 is PUBLISHED, its parent catalog-1 is DRAFT
        final IRI catalogUri = i(makeParentOfDataset1Draft());
        RequestEntity<Void> request = RequestEntity
                .get(url("dataset-1"))
                .header(HttpHeaders.AUTHORIZATION, ALBERT_TOKEN)
                .header(HttpHeaders.ACCEPT, "text/turtle")
                .build();
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<String> result = client.exchange(request, responseType);

        // THEN:
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.OK)));
        assertThat("metadata of the DRAFT parent is returned to a logged-in user",
                parseTurtle(result.getBody()).filter(catalogUri, null, null).isEmpty(), is(false));
    }

    @Test
    @DisplayName("HTTP 200: Draft parent (User is not logged in) is not included")
    public void res200_draftParent_notLoggedIn() throws Exception {
        // GIVEN: dataset-1 is PUBLISHED, its parent catalog-1 is DRAFT
        final IRI catalogUri = i(makeParentOfDataset1Draft());
        RequestEntity<Void> request = RequestEntity
                .get(url("dataset-1"))
                .header(HttpHeaders.ACCEPT, "text/turtle")
                .build();
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<>() {
        };

        // WHEN:
        ResponseEntity<String> result = client.exchange(request, responseType);

        // THEN: the published dataset is returned, but none of the metadata of its DRAFT parent
        assertThat(result.getStatusCode(), is(equalTo(HttpStatus.OK)));
        assertThat("metadata of the DRAFT parent must not be returned to an anonymous user",
                parseTurtle(result.getBody()).filter(catalogUri, null, null).isEmpty(), is(true));
    }

    @Test
    @DisplayName("HTTP 404")
    public void res404() {
        createUserNotFoundTestGetRDF(client, url("nonExisting"));
    }

}
