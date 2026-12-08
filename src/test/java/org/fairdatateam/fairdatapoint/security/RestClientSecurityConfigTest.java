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

import org.fairdatateam.fairdatapoint.Profiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;

// use a non-testing profile to make sure the RestClientSecurityConfig is loaded
@ActiveProfiles(Profiles.PRODUCTION)
@SpringJUnitConfig(RestClientSecurityConfig.class)
@ImportAutoConfiguration({HttpClientAutoConfiguration.class, RestClientAutoConfiguration.class})
public class RestClientSecurityConfigTest {

    private final RestClient restClient;

    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    public RestClientSecurityConfigTest(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }


    @ParameterizedTest
    // loopback, private, and multicast IPs (https://datatracker.ietf.org/doc/html/rfc1918 and rfc6761)
    @ValueSource(strings = {"127.0.0.1", "10.0.0.1", "172.16.0.1", "192.168.0.1", "224.0.0.1"})
    void clientRejectsPrivateIPs(String ipv4) {
        final String privateUri = "http://" + ipv4;
        assertThrows(FilteredHostException.class, () -> {
            restClient.get().uri(privateUri).retrieve().body(String.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1.nip.io", "10.0.0.1.nip.io", "172.16.0.1.nip.io", "192.168.0.1.nip.io"
    })
    void clientRejectsHostnamesResolvingToPrivateIPs(String hostname) {
        FilteredHostException exception = assertThrows(FilteredHostException.class, () -> {
            restClient.get().uri("http://" + hostname).retrieve().toBodilessEntity();
        });
        assertEquals(hostname, exception.getHost());
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///tmp/whatever", "ftp://example.org", "mailto:x@example.org", "something:else"})
    void clientRejectsNonHttpProtocols(String nonHttpUri) {
        // this is actually default RestClient behavior, regardless of RestClientSecurityConfig, but we'll keep it here
        assertThrows(ResourceAccessException.class, () -> {
            restClient.get().uri(nonHttpUri).retrieve().body(String.class);
        });

    }

    @Test
    void legitRedirectIsFollowed() {
        final String persistentUrl = "https://w3id.org/fdp/fdp-o";
        final ResponseEntity<Void> response = restClient.head().uri(persistentUrl).retrieve().toBodilessEntity();
        assertTrue(response.getStatusCode().is2xxSuccessful());
    }
}
