package com.jjoaooliveira.shortener;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class OpenApiDisabledIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config", "/swagger-ui/index.html"})
    void shouldNotExposeContractByDefault(String path) throws Exception {
        // Act and Assert
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(jwt())).andExpect(status().isNotFound());
    }

    @Test
    void shouldNotReadOrWriteYamlInTheApi() throws Exception {
        // Arrange
        var token = jwt().authorities(
            new SimpleGrantedAuthority("resource:create"), new SimpleGrantedAuthority("resource:read:list"));

        // Act and Assert
        mockMvc.perform(get("/api/customers/me/resources").with(token).accept(MediaType.APPLICATION_YAML))
            .andExpect(status().isNotAcceptable());
        mockMvc.perform(post("/api/resources").with(token)
                .contentType(MediaType.APPLICATION_YAML).content("address: https://example.com/yaml"))
            .andExpect(status().isUnsupportedMediaType());
    }
}
