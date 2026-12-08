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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.client.RestClient;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// LLM generated
/**
 * Runs in a separate Surefire fork configured in {@code pom.xml} so that
 * {@code jdk.net.hosts.file} is set at JVM startup without affecting other tests.
 */
@ActiveProfiles(Profiles.PRODUCTION)
@SpringJUnitConfig(RestClientSecurityConfig.class)
@ImportAutoConfiguration({HttpClientAutoConfiguration.class, RestClientAutoConfiguration.class})
class RestClientHostnameSecurityTest {

    private final RestClient restClient;

    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    RestClientHostnameSecurityTest(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }

    @ParameterizedTest
    @CsvSource({
            "loopback.test, 127.0.0.1", "private10.test, 10.0.0.1",
            "private172.test, 172.16.0.1", "private192.test, 192.168.0.1"
    })
    void clientRejectsHostnamesResolvingToPrivateIPs(String hostname, String address) throws UnknownHostException {
        assertEquals(address, InetAddress.getByName(hostname).getHostAddress());
        FilteredHostException exception = assertThrows(FilteredHostException.class, () -> {
            restClient.get().uri("https://" + hostname).retrieve().toBodilessEntity();
        });
        assertEquals(hostname, exception.getHost());
    }
}
