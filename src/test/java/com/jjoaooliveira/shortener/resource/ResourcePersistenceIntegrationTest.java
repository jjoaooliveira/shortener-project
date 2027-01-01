package com.jjoaooliveira.shortener.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResource;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResources;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResourcesRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceByCode;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceByIdRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceRequest;

@Tag("Layer1")
@IntegrationTest
class ResourcePersistenceIntegrationTest {
    @Autowired
    private Resources resources;

    @Autowired
    private CreateResource createResource;

    @Autowired
    private GetResourceById getResourceById;

    @Autowired
    private GetResourceByCode getResourceByCode;

    @Autowired
    private GetAllResources getAllResources;

    @Autowired
    private UpdateResourceById updateResourceById;

    @Autowired
    private DeleteResourceById deleteResourceById;

    private String username;
    private String otherUsername;

    @BeforeEach
    void setUp() {
        // The database is shared with other test classes, so each test uses its own users.
        username = "persistence-" + UUID.randomUUID();
        otherUsername = "persistence-" + UUID.randomUUID();
        authenticateAs(username);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldCreateResourceAndReadItBackByIdAndCode() {
        // Arrange
        // Authenticated as username.

        // Act
        ResourceDTO created = createResource.execute(
            new CreateResourceRequest("https://example.com/page", null, null, null)
        );
        ResourceDTO byId = getResourceById
            .execute(new GetResourceByIdRequest(created.id()))
            .orElseThrow();
        ResourceDTO byCode = getResourceByCode
            .execute(created.code())
            .orElseThrow();

        // Assert
        assertThat(byId.address()).isEqualTo("https://example.com/page");
        assertThat(byId.code()).isEqualTo(created.code());
        assertThat(byCode).isEqualTo(byId);
    }

    @Test
    void shouldUpdateResourceAndPersistUpdatedAddress() {
        // Arrange
        ResourceDTO created = createResource.execute(
            new CreateResourceRequest("https://example.com/original", null, null, null)
        );

        // Act
        ResourceDTO updated = updateResourceById.execute(
            created.id(),
            new UpdateResourceRequest(Optional.of("https://example.com/updated"), null, null)
        );
        ResourceDTO persisted = getResourceById
            .execute(new GetResourceByIdRequest(created.id()))
            .orElseThrow();

        // Assert
        assertThat(updated.address()).isEqualTo("https://example.com/updated");
        assertThat(persisted.address()).isEqualTo("https://example.com/updated");
        assertThat(persisted.createdAt().getEpochSecond())
            .isEqualTo(created.createdAt().getEpochSecond());
    }

    @Test
    void shouldListOnlyResourcesOwnedByAuthenticatedUser() {
        // Arrange
        createResource.execute(new CreateResourceRequest("https://example.com/owned", null, null, null));

        authenticateAs(otherUsername);
        createResource.execute(new CreateResourceRequest("https://example.com/other", null, null, null));

        authenticateAs(username);

        // Act
        Page<ResourceDTO> result =
            getAllResources.execute(new GetAllResourcesRequest(null, PageRequest.of(0, 10)));

        // Assert
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().getFirst().address())
            .isEqualTo("https://example.com/owned");
    }

    @Test
    void shouldPreventOneUserFromUpdatingAnotherUsersResource() {
        // Arrange
        ResourceDTO ownedByFirstUser = createResource.execute(
            new CreateResourceRequest("https://example.com/private", null, null, null)
        );
        authenticateAs(otherUsername);

        // Act
        assertThrows(
            ResourceNotFoundException.class,
            () -> updateResourceById.execute(
                ownedByFirstUser.id(),
                new UpdateResourceRequest(Optional.of("https://example.com/forbidden"), null, null)
            )
        );

        // Assert
        authenticateAs(username);
        ResourceDTO persisted = getResourceById
            .execute(new GetResourceByIdRequest(ownedByFirstUser.id()))
            .orElseThrow();
        assertThat(persisted.address()).isEqualTo("https://example.com/private");
    }

    @Test
    void shouldDeleteResourceAndReturnNotFoundAfterDeletion() {
        // Arrange
        ResourceDTO created = createResource.execute(
            new CreateResourceRequest("https://example.com/delete", null, null, null)
        );

        // Act
        deleteResourceById.execute(new DeleteResourceRequest(created.id()));

        // Assert
        assertThat(resources.findById(created.id())).isEmpty();
    }

    @Test
    void shouldThrowNotFoundWhenDeletingMissingResource() {
        // Arrange
        // No resource is created.

        // Act and Assert
        assertThrows(
            ResourceNotFoundException.class,
            () -> deleteResourceById.execute(new DeleteResourceRequest(999999L))
        );
    }

    @Test
    void shouldReturnEmptyWhenResourceIdDoesNotExist() {
        // Act
        var result =
            getResourceById.execute(new GetResourceByIdRequest(999999L));

        // Assert
        assertThat(result).isEmpty();
    }

    private void authenticateAs(String username) {
        var authentication = new UsernamePasswordAuthenticationToken(
            username,
            "test",
            List.of(
                new SimpleGrantedAuthority("ROLE_USER"),
                new SimpleGrantedAuthority("resource:create"),
                new SimpleGrantedAuthority("resource:read"),
                new SimpleGrantedAuthority("resource:read:list"),
                new SimpleGrantedAuthority("resource:update"),
                new SimpleGrantedAuthority("resource:delete")
            )
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
