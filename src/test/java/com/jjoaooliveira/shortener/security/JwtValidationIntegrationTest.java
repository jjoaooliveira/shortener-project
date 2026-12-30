package com.jjoaooliveira.shortener.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/** Uses the real decoder: signed tokens, with the keys served over HTTP at the configured jwk-set-uri. */
@IntegrationTest
class JwtValidationIntegrationTest {
    // Set by @IntegrationTest. Nothing answers there, so the keys can only come from the jwk-set-uri.
    private static final String ISSUER = "http://localhost/test-issuer";
    private static final String AUDIENCE = "shortener-api";
    private static final String KEY_ID = "test-key";
    private static final RSAKey SIGNING_KEY = generateKey();
    private static final HttpServer JWK_SET_SERVER = startJwkSetServer();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Resources resources;

    private String username;
    private String clientIp;
    private Resource resource;

    @DynamicPropertySource
    static void jwkSetUri(DynamicPropertyRegistry registry) {
        registry.add(
            "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
            () -> "http://127.0.0.1:" + JWK_SET_SERVER.getAddress().getPort() + "/jwks");
    }

    @AfterAll
    static void stopJwkSetServer() {
        JWK_SET_SERVER.stop(0);
    }

    @BeforeEach
    void setUp() {
        username = "user-" + UUID.randomUUID();
        // A distinct client address per test keeps each one within the rate limit.
        clientIp = UUID.randomUUID().toString();
        String code = UUID.randomUUID().toString().substring(0, 8);
        resource = resources.save(
            ResourceFactory.makeResource(code, "https://example.com/page", Instant.now(), username));
    }

    @Test
    void shouldAcceptValidToken() throws Exception {
        // Arrange
        String token = sign(validClaims());

        // Act and Assert
        getResource(token).andExpect(status().isOk());
    }

    @Test
    void shouldAcceptTokenWithSeveralAudiences() throws Exception {
        // Arrange
        String token = sign(validClaims().audience(List.of("account", AUDIENCE)));

        // Act and Assert
        getResource(token).andExpect(status().isOk());
    }

    @Test
    void shouldRejectTokenForAnotherAudience() throws Exception {
        // Arrange
        String token = sign(validClaims().audience("another-api"));

        // Act and Assert
        assertRejected(token, "aud claim is not valid");
    }

    @Test
    void shouldRejectTokenWithoutAudience() throws Exception {
        // Arrange
        String token = sign(validClaims().audience((String) null));

        // Act and Assert
        assertRejected(token, "aud claim is not valid");
    }

    @Test
    void shouldRejectTokenFromAnotherIssuer() throws Exception {
        // Arrange
        String token = sign(validClaims().issuer("http://localhost/another-issuer"));

        // Act and Assert
        assertRejected(token, "iss claim is not valid");
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        // Arrange
        Instant now = Instant.now();
        String token = sign(validClaims()
            .issueTime(Date.from(now.minusSeconds(7200)))
            .expirationTime(Date.from(now.minusSeconds(3600))));

        // Act and Assert
        assertRejected(token, "Jwt expired");
    }

    @Test
    void shouldRejectTokenSignedByAnotherKey() throws Exception {
        // Arrange: same key id, so the published key is found and only the signature differs.
        String token = sign(validClaims(), generateKey());

        // Act and Assert
        assertRejected(token, "Invalid signature");
    }

    @Test
    void shouldGrantAuthoritiesFromScopeAndRolesClaims() throws Exception {
        // Arrange
        String token = sign(validClaims().claim("roles", List.of("USER")));

        // Act
        var result = getResource(token);

        // Assert
        result.andExpect(status().isOk())
            .andExpect(authenticated().withAuthentication(authentication -> {
                assertThat(authentication.getName()).isEqualTo(username);
                assertThat(authentication.getAuthorities())
                    .extracting(GrantedAuthority::getAuthority)
                    .contains("resource:read", "ROLE_USER")
                    .doesNotContain("resource:create", "ROLE_ADMIN");
            }));
    }

    @Test
    void shouldForbidOperationOutsideTokenScope() throws Exception {
        // Arrange
        String token = sign(validClaims().claim("roles", List.of("USER")));

        // Act and Assert
        perform(post("/api/resources")
                .contentType("application/json")
                .content("{\"address\":\"https://example.com/page\"}"), token)
            .andExpect(status().isForbidden());
    }

    private JWTClaimsSet.Builder validClaims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
            .issuer(ISSUER)
            .audience(AUDIENCE)
            .subject(username)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("scope", "resource:read");
    }

    private void assertRejected(String token, String reason) throws Exception {
        getResource(token)
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(
                HttpHeaders.WWW_AUTHENTICATE,
                allOf(containsString("error=\"invalid_token\""), containsString(reason))));
    }

    private ResultActions getResource(String token) throws Exception {
        return perform(get("/api/resources/{id}", resource.getId()), token);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .with(servletRequest -> {
                servletRequest.setRemoteAddr(clientIp);
                return servletRequest;
            }));
    }

    private static String sign(JWTClaimsSet.Builder claims) throws JOSEException {
        return sign(claims, SIGNING_KEY);
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key) throws JOSEException {
        var jwt = new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
            claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(KEY_ID).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static HttpServer startJwkSetServer() {
        // JWKSet.toString() leaves the private key out.
        byte[] body = new JWKSet(SIGNING_KEY).toString().getBytes(StandardCharsets.UTF_8);

        try {
            var server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/jwks", exchange -> {
                try (exchange) {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
