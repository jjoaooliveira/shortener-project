package com.jjoaooliveira.shortener;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

@IntegrationTest
class ShortLinkIntegrationTest {
    private final String username = "short-" + UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldLinkToConfiguredBaseUrlRegardlessOfRequestHost() throws Exception {
        // Act
        ResultActions created = send(post("/api/resources"), "{\"address\":\"https://example.com/a\"}")
            .andExpect(status().isCreated());
        String body = created.andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");
        String shortUrl = "http://localhost:8080/" + JsonPath.read(body, "$.code");
        ResultActions read = send(get("/api/resources/{id}", id), "").andExpect(status().isOk());
        ResultActions updated = send(patch("/api/resources/{id}", id), "{\"address\":\"https://example.com/b\"}")
            .andExpect(status().isOk());

        // Assert
        for (ResultActions response : new ResultActions[] {created, read, updated}) {
            response
                .andExpect(jsonPath("$._links.self.href").value(startsWith("http://other.example/")))
                .andExpect(jsonPath("$._links.short.href").value(shortUrl));
        }
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request
            .header(HttpHeaders.HOST, "other.example")
            .contentType("application/json")
            .content(body)
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(
                    new SimpleGrantedAuthority("resource:create"),
                    new SimpleGrantedAuthority("resource:read"),
                    new SimpleGrantedAuthority("resource:update")))
            .with(servletRequest -> {
                servletRequest.setRemoteAddr(username);
                return servletRequest;
            }));
    }
}
