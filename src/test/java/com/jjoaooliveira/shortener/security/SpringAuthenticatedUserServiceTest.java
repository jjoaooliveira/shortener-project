package com.jjoaooliveira.shortener.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SpringAuthenticatedUserServiceTest {
    private final SpringAuthenticatedUserService service = new SpringAuthenticatedUserService();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReadUsernameAndClaimsFromToken() {
        // Arrange
        Jwt jwt = Jwt.withTokenValue("x")
            .header("alg", "none")
            .subject("user-1")
            .claim("email", "user@example.com")
            .claim("name", " ")
            .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        // Act and Assert
        assertThat(service.getUsername()).isEqualTo("user-1");
        assertThat(service.getClaim("email")).contains("user@example.com");
        assertThat(service.getClaim("name")).isEmpty();
        assertThat(service.getClaim("missing")).isEmpty();
    }

    @Test
    void shouldReturnNoClaimWhenAuthenticationIsNotJwt() {
        // Arrange
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("user-1", null));

        // Act and Assert
        assertThat(service.getClaim("email")).isEmpty();
    }

    @Test
    void shouldThrowExceptionWithoutAuthentication() {
        // Act and Assert
        assertThrows(AuthenticationCredentialsNotFoundException.class, service::getUsername);
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> service.getClaim("email"));
    }
}
