package com.jjoaooliveira.shortener;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class ResourceSortIntegrationTest {
    private static final String FIRST = "https://example.com/a";
    private static final String SECOND = "https://example.com/b";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String username;
    private String clientIp;

    @BeforeEach
    void setUp() {
        username = "sort-" + UUID.randomUUID();
        clientIp = UUID.randomUUID().toString();
        String suffix = UUID.randomUUID().toString().substring(0, 7);
        // The first row is the lowest one in every sortable column.
        insertResource("a" + suffix, FIRST, Instant.parse("2026-01-01T00:00:00Z"));
        insertResource("b" + suffix, SECOND, Instant.parse("2026-01-02T00:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "createdAt", "id", "code", "address", "title", "expiresAt", "code.value", "address.value"
    })
    void shouldSortByExistingField(String field) throws Exception {
        list(field + ",asc")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$..address").value(contains(FIRST, SECOND)));
        list(field + ",desc")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$..address").value(contains(SECOND, FIRST)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"code", "address", "title", "code.value", "address.value"})
    void shouldSortTextFieldIgnoringCase(String field) throws Exception {
        list(field + ",desc,ignorecase")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$..address").value(contains(SECOND, FIRST)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "campoInexistente", "campoInexistente,desc", "code.campoInexistente", "createdAt.campoInexistente",
        "id.value", "code.value.bytes", "createdAt.seconds", "created_at", "lower(code)", "code..value",
        "1", "code;", "_", "username.length", "address.httpUrl", "class", "code.class",
        "id,ignorecase", "createdAt,asc,ignorecase"
    })
    void shouldReturn400ForUnsupportedSort(String sort) throws Exception {
        list(sort)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.detail").value("Sort field is not supported"));
    }

    private ResultActions list(String sort) throws Exception {
        return mockMvc.perform(get("/api/customers/me/resources")
            .param("sort", sort)
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(new SimpleGrantedAuthority("resource:read:list")))
            .with(request -> {
                request.setRemoteAddr(clientIp);
                return request;
            }));
    }

    private void insertResource(String code, String address, Instant createdAt) {
        jdbcTemplate.update(
            "INSERT INTO resources (code, address, created_at, username, title, expires_at) VALUES (?, ?, ?, ?, ?, ?)",
            code, address, Timestamp.from(createdAt), username, "Title " + code, Timestamp.from(createdAt));
    }
}
