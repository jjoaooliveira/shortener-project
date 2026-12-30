package com.jjoaooliveira.shortener.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerService;

@IntegrationTest
class CustomerValidationIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerService customerService;

    @Autowired
    private Customers customers;

    @Test
    void shouldReturn400ForTooLongName() throws Exception {
        // Arrange
        String username = "validation-" + UUID.randomUUID();
        customerService.create(username, "Customer", username + "@example.com");

        // Act
        var result = mockMvc.perform(patch("/api/customers/me")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"" + "a".repeat(256) + "\"}")
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
            .with(request -> {
                request.setRemoteAddr("10.30.0.1");
                return request;
            }));

        // Assert
        result
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.detail").value("Name value is longer than 255 characters"));
        assertThat(customers.findByUsername(username).orElseThrow().getName()).isEqualTo("Customer");
    }
}
