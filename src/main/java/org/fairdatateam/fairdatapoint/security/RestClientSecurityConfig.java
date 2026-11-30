package org.fairdatateam.fairdatapoint.security;

import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures IP address filtering for all auto-configured HTTP client builders (in our case for {@code RestClient}).
 * This implementation is based on the examples from the Spring Boot IO docs.
 * @see <a href="https://docs.spring.io/spring-boot/reference/io/rest-client.html#io.rest-client.global-configuration.inetaddress-filtering">
 * Spring Boot IO docs: Calling REST Services</a>
 */
@Configuration(proxyBeanMethods = false)
public class RestClientSecurityConfig {
    @Bean
    public InetAddressFilter httpClientInetAddressFilter() {
        // only allow external IP addresses
        return InetAddressFilter.externalAddresses();
    }
}
