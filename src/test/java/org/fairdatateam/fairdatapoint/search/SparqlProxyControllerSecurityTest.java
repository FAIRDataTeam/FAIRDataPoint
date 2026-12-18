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

import com.sun.net.httpserver.HttpServer;
import org.eclipse.rdf4j.repository.http.HTTPRepository;
import org.fairdatateam.fairdatapoint.security.RestClientSecurityConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

// LLM generated
@SpringJUnitConfig(classes = {RestClientSecurityConfig.class, SparqlProxyCleaningService.class})
@ImportAutoConfiguration({
        HttpClientAutoConfiguration.class,
        ImperativeHttpClientAutoConfiguration.class,
        RestClientAutoConfiguration.class
})
class SparqlProxyControllerSecurityTest {

    private static final String LOOPBACK_IP = "127.0.0.1";

    private static final byte[] MOCK_RESPONSE_BODY = "{\"results\":{\"bindings\":[]}}".getBytes(StandardCharsets.UTF_8);

    private HttpServer mockSparqlServer;

    private final ClientHttpRequestFactoryBuilder<?> requestFactoryBuilder;

    private final HttpClientSettings httpClientSettings;

    private final RestClient.Builder restClientBuilder;

    private final SparqlProxyCleaningService cleaningService;

    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    SparqlProxyControllerSecurityTest(
            ClientHttpRequestFactoryBuilder<?> requestFactoryBuilder,
            HttpClientSettings httpClientSettings,
            RestClient.Builder restClientBuilder,
            SparqlProxyCleaningService cleaningService
    ) {
        this.requestFactoryBuilder = requestFactoryBuilder;
        this.httpClientSettings = httpClientSettings;
        this.restClientBuilder = restClientBuilder;
        this.cleaningService = cleaningService;
    }

    @BeforeEach
    void startMockSparqlServer() throws IOException {
        mockSparqlServer = HttpServer.create(new InetSocketAddress(LOOPBACK_IP, 0), 0);
        mockSparqlServer.createContext("/", exchange -> {
            exchange.sendResponseHeaders(HttpStatus.OK.value(), MOCK_RESPONSE_BODY.length);
            exchange.getResponseBody().write(MOCK_RESPONSE_BODY);
            exchange.close();
        });
        mockSparqlServer.start();
    }

    @AfterEach
    void stopMockSparqlServer() {
        if (mockSparqlServer != null) {
            mockSparqlServer.stop(0);
        }
    }

    /** Regression test for #1097 where an overzealous InetAddressFilter rejected requests to the SPARQL backend */
    @Test
    void proxySparqlEndpointGetSucceedsForLoopbackBackend() throws UnknownHostException {
        try {
            // create a SparqlProxyController instance with a mock RDF4J repository
            final String sparqlEndpointUrl = "http://%s:%s".formatted(LOOPBACK_IP, mockSparqlServer.getAddress().getPort());
            final HTTPRepository mockRepository = new HTTPRepository(sparqlEndpointUrl, "repository");
            final SparqlProxyController controller = new SparqlProxyController(
                    requestFactoryBuilder,
                    httpClientSettings,
                    mockRepository,
                    restClientBuilder,
                    cleaningService
            );
            // check if the controller can access the mock SPARQL server
            final var response = controller.proxySparqlEndpointGet(
                    new MockHttpServletRequest(), new HttpHeaders(), SparqlProxyController.EXAMPLE_QUERY, null, null
            );

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertArrayEquals(MOCK_RESPONSE_BODY, response.getBody());
        }
        finally {
            mockSparqlServer.stop(0);
        }
    }
}
