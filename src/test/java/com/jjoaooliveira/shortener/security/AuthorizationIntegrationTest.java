package com.jjoaooliveira.shortener.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerService;
import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;

@IntegrationTest
class AuthorizationIntegrationTest {
    private static final String ADDRESS = "https://example.com/page";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerService customerService;

    @Autowired
    private Customers customers;

    @Autowired
    private Resources resources;

    @Autowired
    private CacheManager cacheManager;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private String username;
    private String clientIp;

    @BeforeEach
    void setUp() {
        username = "user-" + UUID.randomUUID();
        // A distinct client address per test keeps each one within the rate limit.
        clientIp = UUID.randomUUID().toString();
    }

    @Test
    void shouldRejectRequestsWithoutToken() throws Exception {
        // Act and Assert
        perform(get("/api/customers/me")).andExpect(status().isUnauthorized());
        perform(get("/api/customers/me/resources")).andExpect(status().isUnauthorized());
        perform(get("/api/resources/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectWritesWithoutToken() throws Exception {
        // Arrange
        Resource resource = createResource();
        createCustomer();

        // Act and Assert
        perform(post("/api/resources").contentType("application/json").content(addressBody()))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
        perform(patch("/api/resources/{id}", resource.getId())
                .contentType("application/json").content(addressBody()))
            .andExpect(status().isUnauthorized());
        perform(delete("/api/resources/{id}", resource.getId())).andExpect(status().isUnauthorized());
        perform(patch("/api/customers/me")
                .contentType("application/json").content("{\"name\":\"Changed\"}"))
            .andExpect(status().isUnauthorized());
        perform(delete("/api/customers/{username}", username)).andExpect(status().isUnauthorized());
        assertThat(resources.existsById(resource.getId())).isTrue();
        assertThat(customers.findByUsername(username).orElseThrow().getName()).isEqualTo("Customer");
    }

    @Test
    void shouldRequireTokenForUnknownApiPaths() throws Exception {
        // Act and Assert
        for (String path : List.of("/api/", "/api/missing", "/api/resources", "/api/resources/", "/api/a/b/c")) {
            perform(get(path)).andExpect(status().isUnauthorized());
            perform(head(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void shouldReturnNotFoundForApiRoot() throws Exception {
        // Act and Assert: "/api" matches the public "/{code}", but no link has this code.
        perform(get("/api")).andExpect(status().isNotFound());
        perform(head("/api")).andExpect(status().isNotFound());
        perform(post("/api")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldNotServeRoutesOutsideApiPrefix() throws Exception {
        // Arrange
        Resource resource = createResource();
        createCustomer();
        authenticate(Map.of(
            "scope", "resource:create resource:read resource:read:list resource:update resource:delete",
            "roles", List.of("USER", "ADMIN")));

        // Act and Assert
        performWithToken(get("/resources/{id}", resource.getId())).andExpect(status().isNotFound());
        performWithToken(patch("/resources/{id}", resource.getId())
                .contentType("application/json").content(addressBody()))
            .andExpect(status().isNotFound());
        performWithToken(delete("/resources/{id}", resource.getId())).andExpect(status().isNotFound());
        performWithToken(get("/customers/me")).andExpect(status().isNotFound());
        performWithToken(get("/customers/me/resources")).andExpect(status().isNotFound());
        performWithToken(delete("/customers/{username}", username)).andExpect(status().isNotFound());
        // The path still matches "/{code}", which only answers GET and HEAD.
        performWithToken(post("/resources").contentType("application/json").content(addressBody()))
            .andExpect(status().isMethodNotAllowed());
        assertThat(resources.existsById(resource.getId())).isTrue();
        assertThat(customers.existsById(username)).isTrue();
    }

    @Test
    void shouldLinkToApiRoutes() throws Exception {
        // Arrange
        Resource resource = createResource();
        createCustomer();
        authenticate(Map.of(
            "scope", "resource:create resource:read resource:read:list",
            "roles", List.of("USER", "ADMIN")));

        // Act and Assert
        performWithToken(get("/api/resources/{id}", resource.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/resources/" + resource.getId()))
            .andExpect(jsonPath("$._links.resources.href")
                .value(startsWith("http://localhost/api/customers/me/resources")));
        performWithToken(post("/api/resources").contentType("application/json").content(addressBody()))
            .andExpect(status().isCreated())
            .andExpect(header().string(HttpHeaders.LOCATION, startsWith("http://localhost/api/resources/")));
        performWithToken(get("/api/customers/me/resources"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._links.self.href")
                .value(startsWith("http://localhost/api/customers/me/resources")));
        performWithToken(get("/api/customers/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/customers/me"));
        performWithToken(get("/api/customers/{username}", username))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/customers/" + username));
    }

    @Test
    void shouldNotAuthenticateFromSession() throws Exception {
        // Arrange
        createCustomer();
        var session = new MockHttpSession();
        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(new TestingAuthenticationToken(username, null, "ROLE_USER")));

        // Act and Assert
        perform(get("/api/customers/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldNotCreateSession() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of("roles", List.of("USER")));

        // Act
        var authenticated = performWithToken(get("/api/customers/me")).andExpect(status().isOk()).andReturn();
        var anonymous = perform(get("/api/customers/me")).andExpect(status().isUnauthorized()).andReturn();

        // Assert
        assertThat(authenticated.getRequest().getSession(false)).isNull();
        assertThat(anonymous.getRequest().getSession(false)).isNull();
    }

    @Test
    void shouldNotExposeLogoutEndpoint() throws Exception {
        // Act and Assert
        perform(get("/logout")).andExpect(status().isNotFound());
        perform(post("/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldForbidResourceOperationsWithoutScope() throws Exception {
        // Arrange
        Resource resource = createResource();
        authenticate(Map.of("roles", List.of("USER")));

        // Act and Assert
        performWithToken(post("/api/resources").contentType("application/json").content(addressBody()))
            .andExpect(status().isForbidden());
        performWithToken(get("/api/resources/{id}", resource.getId())).andExpect(status().isForbidden());
        performWithToken(get("/api/customers/me/resources")).andExpect(status().isForbidden());
        performWithToken(patch("/api/resources/{id}", resource.getId())
                .contentType("application/json").content(addressBody()))
            .andExpect(status().isForbidden());
        performWithToken(delete("/api/resources/{id}", resource.getId())).andExpect(status().isForbidden());
        assertThat(resources.existsById(resource.getId())).isTrue();
    }

    @Test
    void shouldAllowResourceOperationsWithScopeClaim() throws Exception {
        // Arrange
        Resource resource = createResource();
        authenticate(Map.of("scope", "resource:create resource:read resource:update resource:delete"));

        // Act and Assert
        performWithToken(post("/api/resources").contentType("application/json").content(addressBody()))
            .andExpect(status().isCreated());
        performWithToken(get("/api/resources/{id}", resource.getId())).andExpect(status().isOk());
        performWithToken(patch("/api/resources/{id}", resource.getId())
                .contentType("application/json").content(addressBody()))
            .andExpect(status().isOk());
        performWithToken(delete("/api/resources/{id}", resource.getId())).andExpect(status().isNoContent());
    }

    @Test
    void shouldAllowResourceOperationsWithScpClaim() throws Exception {
        // Arrange
        Resource resource = createResource();
        authenticate(Map.of("scp", List.of("resource:read")));

        // Act and Assert
        performWithToken(get("/api/resources/{id}", resource.getId())).andExpect(status().isOk());
    }

    @Test
    void shouldForbidCustomerProfileWithoutUserRole() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of());

        // Act and Assert
        performWithToken(get("/api/customers/me")).andExpect(status().isForbidden());
        performWithToken(patch("/api/customers/me")
                .contentType("application/json").content("{\"name\":\"Changed\"}"))
            .andExpect(status().isForbidden());
        assertThat(customers.findByUsername(username).orElseThrow().getName()).isEqualTo("Customer");
    }

    @Test
    void shouldAllowCustomerProfileWithUserRole() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of("roles", List.of("USER")));

        // Act and Assert
        performWithToken(get("/api/customers/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(username));
        performWithToken(patch("/api/customers/me")
                .contentType("application/json").content("{\"name\":\"Changed\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Changed"));
    }

    @Test
    void shouldNotDoubleRolePrefix() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of("roles", List.of("ROLE_USER")));

        // Act and Assert
        performWithToken(get("/api/customers/me")).andExpect(status().isOk());
    }

    @Test
    void shouldForbidCustomerDeletionWithoutAdminRole() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of("roles", List.of("USER")));

        // Act and Assert
        performWithToken(delete("/api/customers/{username}", username)).andExpect(status().isForbidden());
        assertThat(customers.existsById(username)).isTrue();
    }

    @Test
    void shouldNotGrantRoleFromScopeClaim() throws Exception {
        // Arrange
        createCustomer();
        authenticate(Map.of("scope", "ROLE_ADMIN"));

        // Act and Assert
        performWithToken(delete("/api/customers/{username}", username)).andExpect(status().isForbidden());
        assertThat(customers.existsById(username)).isTrue();
    }

    @Test
    void shouldDeleteCustomerAndEvictCacheForAdmin() throws Exception {
        // Arrange
        createCustomer();
        cacheManager.getCache("customers").put(username, "cached");
        authenticate(Map.of("roles", List.of("ADMIN")));

        // Act and Assert
        performWithToken(delete("/api/customers/{username}", username)).andExpect(status().isNoContent());
        assertThat(customers.existsById(username)).isFalse();
        assertThat(cacheManager.getCache("customers").get(username)).isNull();
    }

    @Test
    void shouldRedirectAnonymousUser() throws Exception {
        // Arrange
        Resource resource = createResource();

        // Act and Assert
        perform(get("/{code}", resource.getCode()))
            .andExpect(status().isFound())
            .andExpect(header().string(HttpHeaders.LOCATION, ADDRESS));
        perform(head("/{code}", resource.getCode())).andExpect(status().isFound());
    }

    @Test
    void shouldReturnNotFoundToAnonymousUserForMissingLink() throws Exception {
        // Act and Assert
        perform(get("/{code}", "missing0")).andExpect(status().isNotFound());
    }

    @Test
    void shouldNotRequireTokenOnErrorDispatch() throws Exception {
        // Act
        var result = perform(post("/error").with(request -> {
            request.setDispatcherType(DispatcherType.ERROR);
            request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 429);
            request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/api/resources");
            return request;
        }));

        // Assert
        result.andExpect(status().isTooManyRequests());
    }

    private void authenticate(Map<String, Object> claims) {
        Jwt jwt = Jwt.withTokenValue("x")
            .header("alg", "none")
            .subject(username)
            .claims(all -> all.putAll(claims))
            .build();
        when(jwtDecoder.decode("x")).thenReturn(jwt);
    }

    private void createCustomer() {
        customerService.create(username, "Customer", username + "@email.com");
    }

    private Resource createResource() {
        String code = UUID.randomUUID().toString().substring(0, 8);
        return resources.save(ResourceFactory.makeResource(code, ADDRESS, Instant.now(), username));
    }

    private String addressBody() {
        return "{\"address\":\"https://example.com/" + username + "\"}";
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr(clientIp);
            return servletRequest;
        }));
    }

    private ResultActions performWithToken(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer x"));
    }
}
