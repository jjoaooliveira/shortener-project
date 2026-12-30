package com.jjoaooliveira.shortener.resource.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeGenerator;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@ExtendWith(MockitoExtension.class)
class ResourceUseCasesTest {
    private static final Long RESOURCE_ID = 1L;
    private static final String USERNAME = "customer-123";
    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T10:15:30Z");
    private static final String CODE = "Ab12Cd34";
    private static final String ADDRESS = "https://example.com/resource";

    @Mock
    private Resources resources;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    @Mock
    private SpringAuthenticatedUserService springAuthenticatedUserService;

    @Mock
    private ResourcePageCache resourcePageCache;

    @Test
    void shouldCreateResourceFromRequestAndReturnSavedResource() {
        // Arrange
        Resource savedResource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        when(resources.save(any(Resource.class))).thenReturn(savedResource);
        when(shortCodeGenerator.generate()).thenReturn(CODE);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache);

        // Act
        ResourceDTO result = useCase.execute(new CreateResourceRequest(ADDRESS));

        // Assert
        ArgumentCaptor<Resource> resourceCaptor = ArgumentCaptor.forClass(Resource.class);
        verify(resources).save(resourceCaptor.capture());
        assertThat(resourceCaptor.getValue().getCode()).isEqualTo(CODE);
        assertThat(resourceCaptor.getValue().getAddress()).isEqualTo(ADDRESS);
        assertThat(resourceCaptor.getValue().getCreatedAt()).isNotNull();
        assertThat(resourceCaptor.getValue().getUsername()).isEqualTo(USERNAME);
        assertThat(result).isEqualTo(new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP));
        verify(resourcePageCache).evict(USERNAME);
    }

    @Test
    void shouldDeleteResourceForCustomer() {
        // Arrange
        when(resources.deleteByIdAndUsername(42L, USERNAME)).thenReturn(1);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        DeleteResourceById useCase = new DeleteResourceById(resources, springAuthenticatedUserService, resourcePageCache);

        // Act
        useCase.execute(new DeleteResourceRequest(42L));

        // Assert
        verify(resources).deleteByIdAndUsername(42L, USERNAME);
        verify(resourcePageCache).evict(USERNAME);
    }

    @Test
    void shouldThrowWhenResourceCannotBeDeleted() {
        // Arrange
        when(resources.deleteByIdAndUsername(42L, USERNAME)).thenReturn(0);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        DeleteResourceById useCase = new DeleteResourceById(resources, springAuthenticatedUserService, resourcePageCache);

        // Act
        assertThrows(
            ResourceNotFoundException.class,
            () -> useCase.execute(new DeleteResourceRequest(42L))
        );

        // Assert
        verify(resources).deleteByIdAndUsername(42L, USERNAME);
        verifyNoInteractions(resourcePageCache);
    }

    @Test
    void shouldReturnAllResourcesForCustomerAsDtos() {
        // Arrange
        Pageable pageable = PageRequest.of(0, 2);
        List<Resource> customerResources = List.of(
            ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME),
            ResourceFactory.makeResource("Cd34Ef56", "https://example.com/other", TIMESTAMP, USERNAME)
        );
        Page<Resource> resourcePage = new PageImpl<>(customerResources, pageable, 5);
        when(resources.findByUsername(USERNAME, pageable)).thenReturn(resourcePage);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        GetAllResources useCase = new GetAllResources(resources, springAuthenticatedUserService);

        // Act
        Page<ResourceDTO> result = useCase.execute(pageable);

        // Assert
        verify(resources).findByUsername(USERNAME, pageable);
        assertThat(result.getContent()).containsExactly(
            new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP),
            new ResourceDTO(null, "Cd34Ef56", "https://example.com/other", TIMESTAMP)
        );
        assertThat(result.getTotalElements()).isEqualTo(5);
        assertThat(result.getNumber()).isZero();
        assertThat(result.getSize()).isEqualTo(2);
    }

    @Test
    void shouldReturnResourceForCustomerAsDto() {
        // Arrange
        Resource resource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.of(resource));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        GetResourceById useCase = new GetResourceById(resources, springAuthenticatedUserService);

        // Act
        Optional<ResourceDTO> result = useCase.execute(new GetResourceByIdRequest(RESOURCE_ID));

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        assertThat(result.isPresent()).isTrue();
        assertThat(result.get()).isEqualTo(new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP));
    }

    @Test
    void shouldReturnOptionalEmptyWhenResourceToGetDoesNotExist() {
        // Arrange
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.empty());
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        GetResourceById useCase = new GetResourceById(resources, springAuthenticatedUserService);

        // Act
        Optional<ResourceDTO> result = useCase.execute(new GetResourceByIdRequest(RESOURCE_ID));

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void shouldUpdateResourceAddress() {
        // Arrange
        Resource resource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.of(resource));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        UpdateResourceById useCase = new UpdateResourceById(resources, springAuthenticatedUserService, resourcePageCache);
        String updatedAddress = "https://example.com/updated";

        // Act
        ResourceDTO result = useCase.execute(RESOURCE_ID, new UpdateResourceRequest(updatedAddress));

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        assertThat(result).isEqualTo(new ResourceDTO(null, CODE, updatedAddress, TIMESTAMP));
        verify(resourcePageCache).evict(USERNAME);
    }

    @Test
    void shouldThrowWhenResourceToUpdateDoesNotExist() {
        // Arrange
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.empty());
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        UpdateResourceById useCase = new UpdateResourceById(resources, springAuthenticatedUserService, resourcePageCache);

        // Act
        assertThrows(
            ResourceNotFoundException.class,
            () -> useCase.execute(RESOURCE_ID, new UpdateResourceRequest(ADDRESS))
        );

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        verifyNoInteractions(resourcePageCache);
    }
}
