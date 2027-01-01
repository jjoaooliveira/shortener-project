package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

import com.jjoaooliveira.shortener.customer.domain.CustomerFactory;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResources;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResourcesRequest;

@IntegrationTest
@Import(CacheAuthorizationIntegrationTest.MethodSecurity.class)
class CacheAuthorizationIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class MethodSecurity {
    }

    @Autowired
    private GetAllResources getAllResources;
    @Autowired
    private GetCustomerByUsername getCustomerByUsername;
    @Autowired
    private Customers customers;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldDenyCachedListWithoutAuthority() {
        Pageable pageable = PageRequest.of(0, 2);
        authenticateAs("carol", "resource:read:list");
        getAllResources.execute(new GetAllResourcesRequest(null, pageable));

        authenticateAs("carol");

        assertThatThrownBy(() -> getAllResources.execute(new GetAllResourcesRequest(null, pageable))).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldDenyCachedCustomerWithoutAdminRole() {
        var request = new GetCustomerByUsernameRequest("dave");
        customers.save(CustomerFactory.create("dave", "dave@example.com", "Dave"));
        authenticateAs("admin", "ROLE_ADMIN");
        getCustomerByUsername.execute(request);

        authenticateAs("dave", "ROLE_USER");

        assertThatThrownBy(() -> getCustomerByUsername.execute(request)).isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticateAs(String username, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(username, null, authorities));
    }
}
