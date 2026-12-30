package com.jjoaooliveira.shortener.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jjoaooliveira.shortener.IntegrationTest;

@IntegrationTest
class CustomerFirstAccessIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String username;
    private String email;
    private String clientIp;

    @BeforeEach
    void setUp() {
        username = "first-" + UUID.randomUUID();
        email = username + "@example.com";
        // A distinct client address per test keeps each one within the rate limit.
        clientIp = UUID.randomUUID().toString();
    }

    @Test
    void shouldCreateCustomerFromTokenOnFirstAccess() throws Exception {
        // Act
        var result = send(get("/api/customers/me"), Map.of("email", email, "name", "Token Name"));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(username))
            .andExpect(jsonPath("$.name").value("Token Name"))
            .andExpect(jsonPath("$.email").value(email));
        assertThat(storedNames()).containsExactly("Token Name");
    }

    @Test
    void shouldNeitherDuplicateNorOverwriteCustomerOnLaterAccess() throws Exception {
        // Arrange
        send(get("/api/customers/me"), Map.of("email", email, "name", "Token Name")).andExpect(status().isOk());
        send(rename("Edited"), Map.of("email", email, "name", "Token Name")).andExpect(status().isOk());

        // Act
        var result = send(get("/api/customers/me"), Map.of("email", "new-" + email, "name", "Other Name"));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Edited"))
            .andExpect(jsonPath("$.email").value(email));
        assertThat(storedNames()).containsExactly("Edited");
    }

    @Test
    void shouldCreateAndRenameCustomerWhenFirstAccessIsPatch() throws Exception {
        // Act
        var result = send(rename("Chosen"), Map.of("email", email, "name", "Token Name"));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Chosen"))
            .andExpect(jsonPath("$.email").value(email));
        assertThat(storedNames()).containsExactly("Chosen");
    }

    @Test
    void shouldTruncateTooLongTokenName() throws Exception {
        // Act
        var result = send(get("/api/customers/me"), Map.of("email", email, "name", "a".repeat(300)));

        // Assert
        result.andExpect(status().isOk());
        assertThat(storedNames()).containsExactly("a".repeat(255));
    }

    @Test
    void shouldReturn400WithoutEmailInToken() throws Exception {
        // Act and Assert
        send(get("/api/customers/me"), Map.of("name", "Token Name")).andExpect(status().isBadRequest());
        send(rename("Chosen"), Map.of("name", "Token Name")).andExpect(status().isBadRequest());
        assertThat(storedNames()).isEmpty();
    }

    @Test
    void shouldReturn400ForTooLongEmailInToken() throws Exception {
        // Arrange
        String longEmail = "a".repeat(250) + "@example.com";

        // Act and Assert
        send(get("/api/customers/me"), Map.of("email", longEmail, "name", "Token Name"))
            .andExpect(status().isBadRequest());
        assertThat(storedNames()).isEmpty();
    }

    @Test
    void shouldNotCreateCustomerWhenFirstAccessIsInvalidPatch() throws Exception {
        // Act and Assert
        send(rename(" "), Map.of("email", email, "name", "Token Name")).andExpect(status().isBadRequest());
        assertThat(storedNames()).isEmpty();
    }

    @Test
    void shouldCreateOneCustomerPerSubjectWithSameEmail() throws Exception {
        // Arrange
        String otherUsername = "first-" + UUID.randomUUID();
        Map<String, Object> claims = Map.of("email", email, "name", "Token Name");

        // Act and Assert
        send(get("/api/customers/me"), claims).andExpect(status().isOk());
        sendAs(otherUsername, get("/api/customers/me"), claims)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(otherUsername));
        assertThat(jdbcTemplate.queryForList(
                "SELECT username FROM customers WHERE email = ?", String.class, email))
            .containsExactlyInAnyOrder(username, otherUsername);
    }

    // Repeated because a single round may not overlap the requests between the lookup and the insert.
    @RepeatedTest(10)
    void shouldCreateSingleCustomerOnSimultaneousFirstAccesses() throws Exception {
        // Arrange
        int threads = 8;
        var barrier = new CyclicBarrier(threads);
        List<Future<Integer>> responses = new ArrayList<>();

        // Act
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                boolean isPatch = i % 4 == 0;
                responses.add(executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return send(isPatch ? rename("Chosen") : get("/api/customers/me"),
                            Map.of("email", email, "name", "Token Name"))
                        .andReturn().getResponse().getStatus();
                }));
            }
        }

        // Assert
        assertThat(responses).extracting(Future::get).containsOnly(200);
        assertThat(storedNames()).containsExactly("Chosen");
    }

    private List<String> storedNames() {
        return jdbcTemplate.queryForList("SELECT name FROM customers WHERE username = ?", String.class, username);
    }

    private static MockHttpServletRequestBuilder rename(String name) {
        return patch("/api/customers/me")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"" + name + "\"}");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Map<String, Object> claims) throws Exception {
        return sendAs(username, request, claims);
    }

    private ResultActions sendAs(
        String subject, MockHttpServletRequestBuilder request, Map<String, Object> claims
    ) throws Exception {
        return mockMvc.perform(request
            .with(jwt()
                .jwt(token -> token.subject(subject).claims(all -> all.putAll(claims)))
                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
            .with(servletRequest -> {
                servletRequest.setRemoteAddr(clientIp);
                return servletRequest;
            }));
    }
}
