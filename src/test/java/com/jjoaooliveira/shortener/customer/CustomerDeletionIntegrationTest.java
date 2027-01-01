package com.jjoaooliveira.shortener.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.customer.domain.CustomerFactory;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;

@IntegrationTest
class CustomerDeletionIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Customers customers;

    @Autowired
    private Resources resources;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String username;
    private String otherUsername;
    private String clientIp;

    @BeforeEach
    void setUp() {
        username = "deletion-" + UUID.randomUUID();
        otherUsername = "deletion-" + UUID.randomUUID();
        // A distinct client address per test keeps each one within the rate limit.
        clientIp = UUID.randomUUID().toString();
    }

    @Test
    void shouldDeleteCustomerAndOnlyTheirLinks() throws Exception {
        // Arrange
        createCustomer(username);
        createCustomer(otherUsername);
        Resource first = createLink(username);
        Resource second = createLink(username);
        Resource other = createLink(otherUsername);

        // Act
        deleteCustomer(username).andExpect(status().isNoContent());

        // Assert
        assertThat(customers.existsById(username)).isFalse();
        assertThat(customers.existsById(otherUsername)).isTrue();
        perform(get("/{code}", first.getCode())).andExpect(status().isNotFound());
        perform(get("/{code}", second.getCode())).andExpect(status().isNotFound());
        perform(get("/{code}", other.getCode())).andExpect(status().isFound());
    }

    @Test
    void shouldEvictCachedCustomerAndLinkList() throws Exception {
        // Arrange
        createCustomer(username);
        createLink(username);
        expectListedLinks(1);
        getCustomer().andExpect(status().isOk());

        // Act
        deleteCustomer(username).andExpect(status().isNoContent());

        // Assert
        expectListedLinks(0);
        getCustomer().andExpect(status().isNotFound());
    }

    @Test
    void shouldDeleteLinksOfUserWithoutCustomerRow() throws Exception {
        // Arrange
        Resource link = createLink(username);
        expectListedLinks(1);

        // Act
        deleteCustomer(username).andExpect(status().isNoContent());

        // Assert
        perform(get("/{code}", link.getCode())).andExpect(status().isNotFound());
        expectListedLinks(0);
    }

    @Test
    void shouldNotLetAnotherUserTakeTheCodesOfTheDeletedCustomer() throws Exception {
        // Arrange
        createCustomer(username);
        Resource link = createLink(username);
        deleteCustomer(username).andExpect(status().isNoContent());

        // Act
        ResultActions result = perform(post("/api/resources")
            .with(user(otherUsername, "resource:create"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"address\":\"https://example.com/other\",\"alias\":\"" + link.getCode() + "\"}"));

        // Assert
        result.andExpect(status().isConflict());
        perform(get("/{code}", link.getCode())).andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn404WhenThereIsNothingToDelete() throws Exception {
        // Act and Assert
        deleteCustomer(username).andExpect(status().isNotFound());
    }

    @Test
    void shouldKeepDataAndCachesWhenDeletionIsRolledBack() throws Exception {
        // Arrange
        createCustomer(username);
        Resource link = createLink(username);
        expectListedLinks(1);
        getCustomer().andExpect(status().isOk());
        // Not in the cached page, so it only shows up if the page is evicted.
        createLink(username);

        // Act
        transactionTemplate.executeWithoutResult(transaction -> {
            try {
                deleteCustomer(username).andExpect(status().isNoContent());
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
            assertThat(cacheManager.getCache("customers").get(username)).isNotNull();
            transaction.setRollbackOnly();
        });

        // Assert
        assertThat(customers.existsById(username)).isTrue();
        assertThat(cacheManager.getCache("customers").get(username)).isNotNull();
        perform(get("/{code}", link.getCode())).andExpect(status().isFound());
        expectListedLinks(1);
    }

    private void createCustomer(String owner) {
        customers.save(CustomerFactory.create(owner, owner + "@example.com", "Customer"));
    }

    private Resource createLink(String owner) {
        String code = UUID.randomUUID().toString().substring(0, 8);
        return resources.save(
            ResourceFactory.makeResource(code, "https://example.com/page", Instant.now(), owner));
    }

    private void expectListedLinks(int total) throws Exception {
        perform(get("/api/customers/me/resources").with(user(username, "resource:read:list")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page.totalElements").value(total));
    }

    private ResultActions getCustomer() throws Exception {
        return perform(get("/api/customers/{username}", username).with(user("admin", "ROLE_ADMIN")));
    }

    private ResultActions deleteCustomer(String target) throws Exception {
        return perform(delete("/api/customers/{username}", target).with(user("admin", "ROLE_ADMIN")));
    }

    private static RequestPostProcessor user(
        String subject, String authority
    ) {
        return jwt()
            .jwt(token -> token.subject(subject))
            .authorities(new SimpleGrantedAuthority(authority));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr(clientIp);
            return servletRequest;
        }));
    }
}
