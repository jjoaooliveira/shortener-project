package com.jjoaooliveira.shortener.security;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean; 
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.SingleResultAuthorizationManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import jakarta.servlet.DispatcherType;

@Configuration
@EnableMethodSecurity
class ShortenerSecurityFilterConfiguration {
    private static final String[] HEALTH_PATHS = {"/actuator/health", "/actuator/health/readiness"};

    @Bean 
    SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsEnabled
    ) throws Exception {
        http
            // Safe only while the Authorization header is the sole credential: no session, no cookie.
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // There is no session to end, and without CSRF the default logout would also capture GET /logout.
            .logout(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests((requests) -> requests
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/{code}").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/{code}").permitAll()
                // Named one by one: everything else under /actuator requires a token.
                .requestMatchers(HttpMethod.GET, HEALTH_PATHS).permitAll()
                .requestMatchers(HttpMethod.HEAD, HEALTH_PATHS).permitAll()
                .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs.yaml").access(apiDocsEnabled
                    ? SingleResultAuthorizationManager.permitAll()
                    : AuthenticatedAuthorizationManager.authenticated())
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        var scopes = new JwtGrantedAuthoritiesConverter();
        scopes.setAuthorityPrefix("");

        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> Stream.concat(
            // Roles come only from the "roles" claim, so a scope cannot grant one.
            scopes.convert(jwt).stream().filter(authority -> !authority.getAuthority().startsWith("ROLE_")),
            roleAuthorities(jwt)
        ).toList());
        return converter;
    }

    private Stream<GrantedAuthority> roleAuthorities(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");

        if (roles == null) {
            return Stream.empty();
        }

        return roles.stream()
            .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
            .map(SimpleGrantedAuthority::new);
    }
}
