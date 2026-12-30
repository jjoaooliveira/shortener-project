package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class ResourceListLinksIntegrationTest {
    private static final String LIST = "http://localhost/api/customers/me/resources";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String username;

    @BeforeEach
    void setUp() {
        username = "links-" + UUID.randomUUID();
    }

    @Test
    void shouldLinkEachItemOnDatabaseAndCacheReads() throws Exception {
        // Arrange
        String code = UUID.randomUUID().toString().substring(0, 8);
        long id = insertResource(code);
        insertResource(UUID.randomUUID().toString().substring(0, 8));

        // Act
        String first = list().andReturn().getResponse().getContentAsString();
        // Written behind the cache's back: only a cached page still has the item.
        jdbcTemplate.update("DELETE FROM resources WHERE username = ?", username);
        ResultActions second = list();

        // Assert
        assertThat(second.andReturn().getResponse().getContentAsString()).isEqualTo(first);
        String item = "$._embedded.resourceDTOList[0]";
        second
            .andExpect(jsonPath(item + ".code").value(code))
            .andExpect(jsonPath(item + "._links.self.href").value("http://localhost/api/resources/" + id))
            .andExpect(jsonPath(item + "._links.short.href").value("http://localhost:8080/" + code))
            .andExpect(jsonPath(item + "._links.resources.href").value(LIST))
            .andExpect(jsonPath("$._links.next.href").value(LIST + "?page=1&size=1&sort=createdAt,asc"));
    }

    private ResultActions list() throws Exception {
        return mockMvc.perform(get("/api/customers/me/resources").param("size", "1")
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(new SimpleGrantedAuthority("resource:read:list")))
            .with(request -> {
                request.setRemoteAddr(username);
                return request;
            }))
            .andExpect(status().isOk());
    }

    private long insertResource(String code) {
        return jdbcTemplate.queryForObject(
            "INSERT INTO resources (code, address, created_at, username) "
                + "VALUES (?, 'https://example.com', clock_timestamp(), ?) RETURNING id",
            Long.class, code, username);
    }
}
