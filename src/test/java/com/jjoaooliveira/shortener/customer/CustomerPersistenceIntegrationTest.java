package com.jjoaooliveira.shortener.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.user.GetCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomerRequest;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

@Tag("Layer1")
@IntegrationTest
class CustomerPersistenceIntegrationTest {
    private static final String EMAIL = "customer@example.com";

    @Autowired
    private GetCustomer getCustomer;

    @Autowired
    private UpdateCustomer updateCustomer;

    @Autowired
    private DeleteCustomerByUsername deleteCustomer;

    @Autowired
    private Customers customers;

    private String username;
    private String otherUsername;

    @BeforeEach
    void setUp() {
        // The database is shared with other test classes, so each test uses its own customers.
        username = "persistence-" + UUID.randomUUID();
        otherUsername = "persistence-" + UUID.randomUUID();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldCreateAndReadCustomerThroughPersistence() {
        // Arrange
        authenticateAs(username, "Customer Name", EMAIL);

        // Act
        CustomerDTO result = getCustomer.execute();

        // Assert
        assertThat(result).isEqualTo(new CustomerDTO(username, "Customer Name", EMAIL));
        assertThat(findPersisted(username)).isEqualTo(result);
    }

    @Test
    void shouldUpdateCustomerNameAndReadUpdatedValue() {
        // Arrange
        authenticateAs(username, "Original Name", EMAIL);
        getCustomer.execute();

        // Act
        CustomerDTO updated = updateCustomer.execute(new UpdateCustomerRequest("Updated Name"));

        // Assert
        assertThat(updated).isEqualTo(new CustomerDTO(username, "Updated Name", EMAIL));
        assertThat(getCustomer.execute()).isEqualTo(updated);
        assertThat(findPersisted(username)).isEqualTo(updated);
    }

    @Test
    void shouldNotCreateCustomerWithoutEmailInToken() {
        // Arrange
        authenticateAs(username, "Customer Name", null);

        // Act
        assertThrows(InvalidValueException.class, () -> getCustomer.execute());

        // Assert
        assertThat(customers.findByUsername(username)).isEmpty();
    }

    @Test
    void shouldPersistCustomersWithTheSameEmail() {
        // Arrange
        authenticateAs(username, "Customer One", EMAIL);
        getCustomer.execute();
        authenticateAs(otherUsername, "Customer Two", EMAIL);

        // Act
        getCustomer.execute();

        // Assert
        assertThat(findPersisted(username)).isEqualTo(new CustomerDTO(username, "Customer One", EMAIL));
        assertThat(findPersisted(otherUsername)).isEqualTo(new CustomerDTO(otherUsername, "Customer Two", EMAIL));
    }

    @Test
    void shouldDeleteCustomerAndVerifyItNoLongerExists() {
        // Arrange
        authenticateAs(username, "Customer Name", EMAIL);
        getCustomer.execute();
        authenticateAs(otherUsername, "Admin", EMAIL, "ROLE_ADMIN");

        // Act
        boolean deleted = deleteCustomer.execute(new DeleteCustomerByUsernameRequest(username));

        // Assert
        assertThat(deleted).isTrue();
        assertThat(customers.findByUsername(username)).isEmpty();
    }

    private CustomerDTO findPersisted(String username) {
        return customers.findByUsername(username)
            .map(CustomerDTO::fromCustomer)
            .orElseThrow();
    }

    private static void authenticateAs(String username, String name, String email) {
        authenticateAs(username, name, email, "ROLE_USER");
    }

    private static void authenticateAs(String username, String name, String email, String authority) {
        Jwt jwt = Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject(username)
            .claim("name", name)
            .claims(claims -> {
                if (email != null) {
                    claims.put("email", email);
                }
            })
            .build();

        SecurityContextHolder.getContext().setAuthentication(
            new JwtAuthenticationToken(jwt, AuthorityUtils.createAuthorityList(authority))
        );
    }
}
