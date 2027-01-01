package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
class ErrorResponseIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String username;

    @BeforeEach
    void setUp() {
        username = "errors-" + UUID.randomUUID();
    }

    @Test
    void shouldReturn404ForUnknownResource() throws Exception {
        expectProblem(send(patchAddress(999999L, "https://example.com/unknown")), 404);
        expectProblem(send(delete("/api/resources/999999")), 404);
    }

    @Test
    void shouldReturn400ForFirstAccessWithoutEmailInToken() throws Exception {
        expectProblem(send(get("/api/customers/me")), 400)
            .andExpect(jsonPath("$.detail").value("Token has no email claim"));
    }

    @Test
    void shouldReturn400ForInvalidAddress() throws Exception {
        expectProblem(send(json(post("/api/resources"), "{\"address\":\"javascript:alert(1)\"}")), 400)
            .andExpect(jsonPath("$.detail").value("Address value is not an absolute http or https URL"));
        expectProblem(send(json(post("/api/resources"), "{\"address\":\"not a url\"}")), 400);
    }

    @Test
    void shouldReturn400ForMissingAddress() throws Exception {
        expectProblem(send(json(post("/api/resources"), "{}")), 400)
            .andExpect(jsonPath("$.detail").value("Address value is null or blank"))
            .andExpect(jsonPath("$.field").value("address"));
        long id = insertResource("https://example.com/missing");
        expectProblem(send(json(patch("/api/resources/{id}", id), "{\"address\":null}")), 400);
    }

    @Test
    void shouldReturn400ForMissingName() throws Exception {
        jdbcTemplate.update("INSERT INTO customers (username, name, email) VALUES (?, ?, ?)",
            username, "Name", username + "@example.com");

        expectProblem(send(json(patch("/api/customers/me"), "{}")), 400)
            .andExpect(jsonPath("$.detail").value("Name value is null or blank"));
    }

    @Test
    void shouldReturn400ForMalformedJson() throws Exception {
        expectProblem(send(json(post("/api/resources"), "{\"address\":")), 400);
    }

    @Test
    void shouldReturn401WithoutToken() throws Exception {
        mockMvc.perform(get("/api/customers/me").with(request -> {
            request.setRemoteAddr("10.20.0.1");
            return request;
        })).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldLoadAndFixLegacyInvalidAddress() throws Exception {
        long id = insertResource("not a url");

        send(get("/api/resources/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.address").value("not a url"));
        expectProblem(send(patchAddress(id, "still not a url")), 400);
        send(patchAddress(id, "https://example.com/fixed-" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.address").value("https://example.com/fixed-" + id));

        assertThat(jdbcTemplate.queryForObject("SELECT address FROM resources WHERE id = ?", String.class, id))
            .isEqualTo("https://example.com/fixed-" + id);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "javascript:alert(1)", "not a url", "example.com", "/relative", "data:text/html,x", "ftp://example.com/file"
    })
    void shouldNotRedirectToLegacyInvalidAddress(String address) throws Exception {
        String code = codeOf(insertResource(address));

        redirect(get("/{code}", code))
            .andExpect(status().isNotFound())
            .andExpect(header().doesNotExist("Location"));
        redirect(head("/{code}", code))
            .andExpect(status().isNotFound())
            .andExpect(header().doesNotExist("Location"));
    }

    @Test
    void shouldRedirectAgainAfterLegacyAddressIsFixed() throws Exception {
        long id = insertResource("javascript:alert(1)");
        String code = codeOf(id);

        send(patchAddress(id, "https://example.com/fixed")).andExpect(status().isOk());

        redirect(get("/{code}", code))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "https://example.com/fixed"));
    }

    private ResultActions redirect(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr("10.20.0.2");
            return servletRequest;
        }));
    }

    private String codeOf(long id) {
        return jdbcTemplate.queryForObject("SELECT code FROM resources WHERE id = ?", String.class, id);
    }

    private long insertResource(String address) {
        String code = UUID.randomUUID().toString().substring(0, 8);

        return jdbcTemplate.queryForObject(
            "INSERT INTO resources (code, address, created_at, username) VALUES (?, ?, now(), ?) RETURNING id",
            Long.class, code, address, username);
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(
                    new SimpleGrantedAuthority("resource:create"),
                    new SimpleGrantedAuthority("resource:read"),
                    new SimpleGrantedAuthority("resource:read:list"),
                    new SimpleGrantedAuthority("resource:update"),
                    new SimpleGrantedAuthority("resource:delete"),
                    new SimpleGrantedAuthority("ROLE_USER"),
                    new SimpleGrantedAuthority("ROLE_ADMIN")))
            .with(servletRequest -> {
                servletRequest.setRemoteAddr("10.20.0.1");
                return servletRequest;
            }));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder patchAddress(long id, String address) {
        return json(patch("/api/resources/{id}", id), "{\"address\":\"" + address + "\"}");
    }

    private static ResultActions expectProblem(ResultActions result, int expectedStatus) throws Exception {
        return result
            .andExpect(status().is(expectedStatus))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus));
    }
}
