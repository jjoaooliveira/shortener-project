package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.jayway.jsonpath.JsonPath;

/** Uses a real server: MockMvc skips the Tomcat valve that reads the X-Forwarded-* headers. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "JWT_ISSUER_URI=http://localhost/test-issuer",
    "shortener.base-url=https://sho.rt/",
    "shortener.rate-limit.capacity=2",
    "shortener.rate-limit.period=1h"
})
@Import(TestcontainersConfiguration.class)
class ForwardedHeadersIntegrationTest {
    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private String username;

    @BeforeEach
    void setUp() {
        username = "proxy-" + UUID.randomUUID();
        when(jwtDecoder.decode(anyString())).thenReturn(Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject(username)
            .claim("scope", "resource:read resource:read:list")
            .build());
    }

    // The test client connects from the loopback address, which Tomcat trusts as a proxy by default.
    @Test
    void shouldLimitEachForwardedClientSeparately() throws Exception {
        // Act & Assert
        assertThat(statusFor("203.0.113.1")).isEqualTo(404);
        assertThat(statusFor("203.0.113.1")).isEqualTo(404);
        assertThat(statusFor("203.0.113.1")).isEqualTo(429);
        assertThat(statusFor("203.0.113.2")).isEqualTo(404);
    }

    @Test
    void shouldIgnoreAddressesTheClientPutBeforeTheOneAddedByTheProxy() throws Exception {
        // Act & Assert
        assertThat(statusFor("198.51.100.1, 203.0.113.3")).isEqualTo(404);
        assertThat(statusFor("198.51.100.2, 203.0.113.3")).isEqualTo(404);
        assertThat(statusFor("198.51.100.3, 203.0.113.3")).isEqualTo(429);
    }

    @Test
    void shouldBuildLinksFromForwardedSchemeHostAndPort() throws Exception {
        // Arrange
        String code = UUID.randomUUID().toString().substring(0, 8);
        Long id = jdbcTemplate.queryForObject(
            "INSERT INTO resources (code, address, created_at, username) "
                + "VALUES (?, 'https://example.com', now(), ?) RETURNING id",
            Long.class, code, username);

        // Act
        String resource = get("/api/resources/" + id,
            "X-Forwarded-For", "203.0.113.4", "X-Forwarded-Proto", "https",
            "X-Forwarded-Host", "links.example", "X-Forwarded-Port", "8443").body();
        String list = get("/api/customers/me/resources",
            "X-Forwarded-For", "203.0.113.4", "X-Forwarded-Proto", "https",
            "X-Forwarded-Host", "links.example").body();

        // Assert
        assertThat(JsonPath.<String>read(resource, "$._links.self.href"))
            .isEqualTo("https://links.example:8443/api/resources/" + id);
        assertThat(JsonPath.<String>read(list, "$._links.self.href"))
            .startsWith("https://links.example/api/customers/me/resources");
        assertThat(JsonPath.<String>read(list, "$._embedded.resourceDTOList[0]._links.self.href"))
            .isEqualTo("https://links.example/api/resources/" + id);
        assertThat(JsonPath.<String>read(list, "$._embedded.resourceDTOList[0]._links.short.href"))
            .isEqualTo("https://sho.rt/" + code);
    }

    /** With no trusted address, the test client stands for one that reaches the API without the proxy. */
    @Nested
    @TestPropertySource(properties = "server.tomcat.remoteip.internal-proxies=192.0.2.1/32")
    class DirectClient {

        @Test
        void shouldIgnoreForwardedHeaders() throws Exception {
            // Act
            var first = get("/api/customers/me/resources",
                "X-Forwarded-For", "203.0.113.5", "X-Forwarded-Proto", "https", "X-Forwarded-Host", "evil.example");

            // Assert
            assertThat(JsonPath.<String>read(first.body(), "$._links.self.href"))
                .startsWith("http://localhost:" + port + "/");
            assertThat(statusFor("203.0.113.6")).isEqualTo(404);
            assertThat(statusFor("203.0.113.7")).isEqualTo(429);
        }
    }

    private int statusFor(String forwardedFor) throws Exception {
        return get("/unknown1", "X-Forwarded-For", forwardedFor).statusCode();
    }

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).headers(headers);
        if (path.startsWith("/api/")) {
            request.header("Authorization", "Bearer token");
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
