package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResource;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResources;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResourcesRequest;

@IntegrationTest
class CacheRaceIntegrationTest {
    private static final String USERNAME = "cache-race";
    private static final String FIRST = "https://example.com/first";
    private static final String SECOND = "https://example.com/created-during-the-read";

    @Autowired
    private CreateResource createResource;
    @Autowired
    private GetAllResources getAllResources;
    @MockitoSpyBean
    private DestinationPolicy destinationPolicy;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldNotKeepAListReadBeforeALinkWasCreated() {
        // Arrange: the second link is created after the query of the list and before its result goes to the cache.
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(
            USERNAME, null, "resource:create", "resource:read:list", "ROLE_USER"));
        var request = new GetAllResourcesRequest(null, PageRequest.of(0, 10, Sort.by("createdAt")));
        createResource.execute(new CreateResourceRequest(FIRST, null, null, null));
        doAnswer(invocation -> {
            createResource.execute(new CreateResourceRequest(SECOND, null, null, null));
            return invocation.callRealMethod();
        }).doCallRealMethod().when(destinationPolicy).blocks(any());

        // Act
        var during = getAllResources.execute(request);
        var after = getAllResources.execute(request);

        // Assert
        assertThat(during).extracting(ResourceDTO::address).containsExactly(FIRST);
        assertThat(after).extracting(ResourceDTO::address).containsExactly(FIRST, SECOND);
    }
}
