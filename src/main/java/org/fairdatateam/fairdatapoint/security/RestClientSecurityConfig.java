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
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Configures IP address filtering for all auto-configured HTTP client builders (in our case for {@code RestClient}).
 * This implementation is based on the examples from the Spring Boot IO docs.
 * @see <a href="https://docs.spring.io/spring-boot/reference/io/rest-client.html#io.rest-client.global-configuration.inetaddress-filtering">
 * Spring Boot IO docs: Calling REST Services</a>
 */
@Profile(Profiles.NON_TESTING)
@Configuration(proxyBeanMethods = false)
public class RestClientSecurityConfig {
    @Bean
    public InetAddressFilter httpClientInetAddressFilter() {
        // only allow external IP addresses
        return InetAddressFilter.externalAddresses();
    }
}
