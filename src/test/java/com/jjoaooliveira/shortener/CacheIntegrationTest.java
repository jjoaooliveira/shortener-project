package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jjoaooliveira.shortener.customer.domain.Customer;
import com.jjoaooliveira.shortener.customer.domain.CustomerFactory;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomerRequest;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResource;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResources;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResourcesRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceRequest;

@IntegrationTest
class CacheIntegrationTest {
    private static final String ADDRESS = "https://example.com/resource";
    private static final Pageable FIRST_PAGE = PageRequest.of(0, 2, Sort.by("createdAt"));

    @Autowired
    private CreateResource createResource;
    @Autowired
    private GetAllResources getAllResources;
    @Autowired
    private UpdateResourceById updateResourceById;
    @Autowired
    private DeleteResourceById deleteResourceById;
    @Autowired
    private GetCustomerByUsername getCustomerByUsername;
    @Autowired
    private UpdateCustomer updateCustomer;
    @Autowired
    private Resources resources;
    @Autowired
    private Customers customers;
    @Autowired
    private CacheManager cacheManager;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        resources.deleteAll();
        customers.deleteAll();
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        authenticateAs("alice");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldCreateNewResourceEveryTimeForTheSameAddress() {
        ResourceDTO first = create(ADDRESS);
        ResourceDTO second = create(ADDRESS);
        authenticateAs("bob");
        ResourceDTO third = create(ADDRESS);

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(third.id()).isNotIn(first.id(), second.id());
        assertThat(resources.count()).isEqualTo(3);
    }

    @Test
    void shouldServeSecondListReadFromCacheWithSameContentTotalAndSort() {
        create(ADDRESS + "/1");
        create(ADDRESS + "/2");
        create(ADDRESS + "/3");
        Pageable pageable = PageRequest.of(0, 2, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));

        Page<ResourceDTO> first = getAllResources.execute(new GetAllResourcesRequest(null, pageable));
        resources.deleteAll();
        Page<ResourceDTO> second = getAllResources.execute(new GetAllResourcesRequest(null, pageable));

        assertThat(second.getContent()).hasSize(2).isEqualTo(first.getContent());
        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(second.getSort()).isEqualTo(pageable.getSort());
        assertThat(second.getPageable()).isEqualTo(first.getPageable());
    }

    @Test
    void shouldCacheEmptyList() {
        getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));
        saveDirectly("alice");

        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();
    }

    @Test
    void shouldCacheEachPageSizeAndSortSeparately() {
        create(ADDRESS + "/1");
        create(ADDRESS + "/2");
        create(ADDRESS + "/3");

        Page<ResourceDTO> firstPage = getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));
        Page<ResourceDTO> secondPage = getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE.next()));
        Page<ResourceDTO> larger = getAllResources.execute(new GetAllResourcesRequest(null, PageRequest.of(0, 3, Sort.by("createdAt"))));
        Page<ResourceDTO> descending = getAllResources.execute(new GetAllResourcesRequest(
                null, PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "createdAt"))));

        assertThat(secondPage.getContent()).extracting(ResourceDTO::address).containsExactly(ADDRESS + "/3");
        assertThat(larger.getContent()).hasSize(3);
        assertThat(descending.getContent()).extracting(ResourceDTO::address)
                .containsExactly(ADDRESS + "/3", ADDRESS + "/2");
        assertThat(firstPage.getContent()).extracting(ResourceDTO::address)
                .containsExactly(ADDRESS + "/1", ADDRESS + "/2");
    }

    @Test
    void shouldNotShowOneUsersCachedListToAnother() {
        create(ADDRESS);
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).hasSize(1);

        authenticateAs("bob");

        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();
    }

    @Test
    void shouldEvictOnlyTheCachedListsOfTheUserWhoWrote() {
        // Usernames chosen so that an unescaped pattern for "a*" would also match "ab".
        authenticateAs("ab");
        getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));
        saveDirectly("ab");

        authenticateAs("a*");
        getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));
        create(ADDRESS);

        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).hasSize(1);
        authenticateAs("ab");
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();
    }

    @Test
    void shouldRefreshListAfterCreateUpdateAndDelete() {
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();

        ResourceDTO created = create(ADDRESS);
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).extracting(ResourceDTO::address).containsExactly(ADDRESS);

        updateResourceById.execute(created.id(), new UpdateResourceRequest(Optional.of(ADDRESS + "/updated"), null, null));
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).extracting(ResourceDTO::address)
                .containsExactly(ADDRESS + "/updated");

        deleteResourceById.execute(new DeleteResourceRequest(created.id()));
        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();
    }

    @Test
    void shouldEvictListOnlyAfterTransactionCommits() {
        ResourceDTO created = create(ADDRESS);
        getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));

        transactionTemplate.executeWithoutResult(status -> {
            deleteResourceById.execute(new DeleteResourceRequest(created.id()));
            assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).hasSize(1);
        });

        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).isEmpty();
    }

    @Test
    void shouldKeepCachedListWhenWriteIsRolledBack() {
        ResourceDTO created = create(ADDRESS);
        getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE));
        saveDirectly("alice");

        transactionTemplate.executeWithoutResult(status -> {
            deleteResourceById.execute(new DeleteResourceRequest(created.id()));
            status.setRollbackOnly();
        });

        assertThat(getAllResources.execute(new GetAllResourcesRequest(null, FIRST_PAGE))).hasSize(1);
    }

    @Test
    void shouldNotDeleteAnotherUsersResource() {
        ResourceDTO created = create(ADDRESS);
        authenticateAs("bob");

        assertThatThrownBy(() -> deleteResourceById.execute(new DeleteResourceRequest(created.id())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldServeSecondCustomerLookupFromCache() {
        customers.save(CustomerFactory.create("alice", "alice@example.com", "Alice"));

        Optional<CustomerDTO> first = findCustomer("alice");
        renameDirectly("alice", "Changed");
        Optional<CustomerDTO> second = findCustomer("alice");

        assertThat(first).contains(new CustomerDTO("alice", "Alice", "alice@example.com"));
        assertThat(second).isEqualTo(first);
    }

    @Test
    void shouldNotCacheMissingCustomer() {
        assertThat(findCustomer("alice")).isEmpty();
        assertThat(findCustomer("alice")).isEmpty();

        customers.save(CustomerFactory.create("alice", "alice@example.com", "Alice"));

        assertThat(findCustomer("alice")).isPresent();
    }

    @Test
    void shouldReturnFreshCustomerAfterUpdate() {
        customers.save(CustomerFactory.create("alice", "alice@example.com", "Alice"));
        findCustomer("alice");

        updateCustomer.execute(new UpdateCustomerRequest("Alice Updated"));

        assertThat(findCustomer("alice")).map(CustomerDTO::name).contains("Alice Updated");
    }

    private ResourceDTO create(String address) {
        return createResource.execute(new CreateResourceRequest(address, null, null, null));
    }

    private Optional<CustomerDTO> findCustomer(String username) {
        return getCustomerByUsername.execute(new GetCustomerByUsernameRequest(username));
    }

    private void saveDirectly(String username) {
        resources.save(ResourceFactory.makeResource(
                UUID.randomUUID().toString().substring(0, 8), ADDRESS, Instant.now(), username));
    }

    private void renameDirectly(String username, String name) {
        Customer customer = customers.findByUsername(username).orElseThrow();
        customer.updateName(name);
        customers.save(customer);
    }

    private static void authenticateAs(String username) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(
                username, null,
                "resource:create", "resource:read", "resource:read:list", "resource:update", "resource:delete",
                "ROLE_USER", "ROLE_ADMIN"));
    }
}
