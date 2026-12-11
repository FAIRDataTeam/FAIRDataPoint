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
package org.fairdatateam.fairdatapoint.security;

import com.sun.net.httpserver.HttpServer;
import org.fairdatateam.fairdatapoint.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// LLM generated
@ActiveProfiles(Profiles.PRODUCTION)
@SpringJUnitConfig({RestClientSecurityConfig.class, RestClientRedirectSecurityTest.LocalServerConfig.class})
@ImportAutoConfiguration({HttpClientAutoConfiguration.class, RestClientAutoConfiguration.class})
class RestClientRedirectSecurityTest {

    private static final String REDIRECT_SERVER_HOST = "127.0.0.1";
    private static final String FIRST_PATH = "/first";
    private static final String SECOND_PATH = "/second";
    private static final String DESTINATION_PATH = "/destination";

    @Configuration(proxyBeanMethods = false)
    static class LocalServerConfig {
        @Bean
        @Primary
        InetAddressFilter testInetAddressFilter(
                @Qualifier("httpClientInetAddressFilter") InetAddressFilter productionFilter
        ) {
            // Only the redirect server is exempt; every other address uses the production policy.
            return productionFilter.or(InetAddressFilter.of(REDIRECT_SERVER_HOST));
        }
    }

    private final RestClient restClient;
    private HttpServer redirectServer;
    // JUnit's default per-method lifecycle creates fresh counters for each test invocation,
    // including each parameterized case; @BeforeEach does not reset them.
    private final AtomicInteger firstHopCount = new AtomicInteger();
    private final AtomicInteger secondHopCount = new AtomicInteger();
    private final AtomicInteger destinationCount = new AtomicInteger();
    private String redirectTarget;
    private boolean blockAfterFirstHop;

    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    RestClientRedirectSecurityTest(RestClient.Builder builder) {
        this.restClient = builder.build();
    }

    @BeforeEach
    void startServer() throws IOException {
        redirectServer = HttpServer.create(new InetSocketAddress(REDIRECT_SERVER_HOST, 0), 0);
        redirectServer.createContext(FIRST_PATH, exchange -> {
            firstHopCount.incrementAndGet();
            exchange.getResponseHeaders().set("Location", blockAfterFirstHop ? redirectTarget : redirectServerUrl(SECOND_PATH));
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        redirectServer.createContext(SECOND_PATH, exchange -> {
            secondHopCount.incrementAndGet();
            exchange.getResponseHeaders().set("Location", redirectTarget);
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        redirectServer.createContext(DESTINATION_PATH, exchange -> {
            destinationCount.incrementAndGet();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        redirectServer.start();
    }

    @AfterEach
    void stopServer() {
        if (redirectServer != null) {
            redirectServer.stop(0);
        }
    }

    /** Verifies that an allowed redirect chain reaches its destination. */
    @Test
    void followsAllowedRedirectChain() {
        redirectTarget = redirectServerUrl(DESTINATION_PATH);

        assertTrue(restClient.get().uri(redirectServerUrl(FIRST_PATH)).retrieve().toBodilessEntity()
                .getStatusCode().is2xxSuccessful());
        assertEquals(1, firstHopCount.get());
        assertEquals(1, secondHopCount.get());
        assertEquals(1, destinationCount.get());
    }

    /** Verifies that private destinations are rejected at either redirect hop. */
    @ParameterizedTest
    @CsvSource({
            "127.0.0.2, true", "10.0.0.1, true", "172.16.0.1, true", "192.168.0.1, true",
            "127.0.0.2, false", "10.0.0.1, false", "172.16.0.1, false", "192.168.0.1, false"
    })
    void rejectsPrivateDestinationAtEveryRedirectHop(String host, boolean block) {
        redirectTarget = url(host, DESTINATION_PATH);
        blockAfterFirstHop = block;

        FilteredHostException exception = assertThrows(FilteredHostException.class,
                () -> restClient.get().uri(redirectServerUrl(FIRST_PATH)).retrieve().toBodilessEntity());
        assertEquals(host, exception.getHost());
        assertEquals(1, firstHopCount.get());
        assertEquals(block ? 0 : 1, secondHopCount.get());
        assertEquals(0, destinationCount.get());
    }

    private String redirectServerUrl(String path) {
        return url(REDIRECT_SERVER_HOST, path);
    }

    private String url(String host, String path) {
        return "http://" + host + ":" + redirectServer.getAddress().getPort() + path;
    }
}
