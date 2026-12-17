package com.wasim.hotel.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.jwt.JwtValidators;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    @Bean
    SecretKey jwtSecretKey(@Value("${security.jwt.secret}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey, @Value("${security.jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/hotels/payments/razorpay/webhook").permitAll()
                        .requestMatchers(HttpMethod.GET, "/hotels/bookings/mine").authenticated()
                        .requestMatchers(HttpMethod.POST, "/hotels/bookings/*/checkout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/hotels/bookings").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/hotels/bookings/occupancy").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/hotels/bookings/*/check-in").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/hotels/bookings/*/check-out").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/hotels/bookings/*/assign-rooms").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/hotels/bookings/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/hotels/physical-rooms/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/hotels/bookings").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/hotels/bookings/*").authenticated()
                        .requestMatchers(HttpMethod.GET, "/hotels/**").permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }
}