package com.jjoaooliveira.shortener.resource.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.AliasAlreadyInUseException;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceExpiredException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeGenerator;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeUnavailableException;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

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

    @Mock
    private DestinationPolicy destinationPolicy;

    @Test
    void shouldCreateResourceFromRequestAndReturnSavedResource() {
        // Arrange
        Resource savedResource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        when(resources.save(any(Resource.class))).thenReturn(savedResource);
        when(shortCodeGenerator.generate()).thenReturn(CODE);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        ResourceDTO result = useCase.execute(new CreateResourceRequest(ADDRESS, null, null, null));

        // Assert
        ArgumentCaptor<Resource> resourceCaptor = ArgumentCaptor.forClass(Resource.class);
        verify(resources).save(resourceCaptor.capture());
        assertThat(resourceCaptor.getValue().getCode()).isEqualTo(CODE);
        assertThat(resourceCaptor.getValue().getAddress()).isEqualTo(ADDRESS);
        assertThat(resourceCaptor.getValue().getCreatedAt()).isNotNull();
        assertThat(resourceCaptor.getValue().getUsername()).isEqualTo(USERNAME);
        assertThat(result).isEqualTo(new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP, null, null, false));
        verify(resourcePageCache).evict(USERNAME);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "duplicate key value violates unique constraint \"resources_code_key\"",
        "duplicar valor da chave viola a restrição de unicidade \"resources_code_key\"",
        "llave duplicada viola restricción de unicidad «resources_code_key»"
    })
    void shouldRetryWithAnotherCodeAndNewEntityWhenCodeCollides(String databaseMessage) {
        // Arrange
        when(shortCodeGenerator.generate()).thenReturn("taken001", CODE);
        when(resources.save(any(Resource.class)))
            .thenThrow(uniqueViolation(databaseMessage))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        ResourceDTO result = useCase.execute(new CreateResourceRequest(ADDRESS, null, null, null));

        // Assert
        ArgumentCaptor<Resource> resourceCaptor = ArgumentCaptor.forClass(Resource.class);
        verify(resources, times(2)).save(resourceCaptor.capture());
        assertThat(resourceCaptor.getAllValues()).doesNotHaveDuplicates()
            .extracting(Resource::getCode).containsExactly("taken001", CODE);
        assertThat(result.code()).isEqualTo(CODE);
        verify(resourcePageCache, times(1)).evict(USERNAME);
    }

    @Test
    void shouldGiveUpAfterFiveCollisions() {
        // Arrange
        when(shortCodeGenerator.generate()).thenReturn(CODE);
        when(resources.save(any(Resource.class))).thenThrow(uniqueViolation("unique constraint \"resources_code_key\""));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        assertThrows(
            ShortCodeUnavailableException.class,
            () -> useCase.execute(new CreateResourceRequest(ADDRESS, null, null, null))
        );

        // Assert
        verify(resources, times(5)).save(any(Resource.class));
        verifyNoInteractions(resourcePageCache);
    }

    @Test
    void shouldNotRetryOtherIntegrityViolations() {
        // Arrange
        DataIntegrityViolationException violation = uniqueViolation("unique constraint \"another_constraint\"");
        when(shortCodeGenerator.generate()).thenReturn(CODE);
        when(resources.save(any(Resource.class))).thenThrow(violation);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        DataIntegrityViolationException thrown = assertThrows(
            DataIntegrityViolationException.class,
            () -> useCase.execute(new CreateResourceRequest(ADDRESS, null, null, null))
        );

        // Assert
        assertThat(thrown).isSameAs(violation);
        verify(resources, times(1)).save(any(Resource.class));
        verifyNoInteractions(resourcePageCache);
    }

    @Test
    void shouldRejectUnsupportedSortFieldWithoutQuerying() {
        // Arrange
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        GetAllResources useCase = new GetAllResources(resources, springAuthenticatedUserService, destinationPolicy);
        Pageable pageable = PageRequest.of(0, 2, Sort.by("createdAt", "unknown"));

        // Act
        assertThrows(InvalidValueException.class, () -> useCase.execute(new GetAllResourcesRequest(null, pageable)));

        // Assert
        verifyNoInteractions(resources);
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
        GetAllResources useCase = new GetAllResources(resources, springAuthenticatedUserService, destinationPolicy);

        // Act
        Page<ResourceDTO> result = useCase.execute(new GetAllResourcesRequest(null, pageable));

        // Assert
        verify(resources).findByUsername(USERNAME, pageable);
        assertThat(result.getContent()).containsExactly(
            new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP, null, null, false),
            new ResourceDTO(null, "Cd34Ef56", "https://example.com/other", TIMESTAMP, null, null, false)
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
        GetResourceById useCase = new GetResourceById(resources, springAuthenticatedUserService, destinationPolicy);

        // Act
        Optional<ResourceDTO> result = useCase.execute(new GetResourceByIdRequest(RESOURCE_ID));

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        assertThat(result.isPresent()).isTrue();
        assertThat(result.get()).isEqualTo(new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP, null, null, false));
    }

    @Test
    void shouldReturnOptionalEmptyWhenResourceToGetDoesNotExist() {
        // Arrange
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.empty());
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        GetResourceById useCase = new GetResourceById(resources, springAuthenticatedUserService, destinationPolicy);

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
        UpdateResourceById useCase = new UpdateResourceById(
            resources, springAuthenticatedUserService, resourcePageCache, destinationPolicy);
        String updatedAddress = "https://example.com/updated";

        // Act
        ResourceDTO result = useCase.execute(RESOURCE_ID, new UpdateResourceRequest(Optional.of(updatedAddress), null, null));

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        assertThat(result).isEqualTo(new ResourceDTO(null, CODE, updatedAddress, TIMESTAMP, null, null, false));
        verify(resourcePageCache).evict(USERNAME);
    }

    @Test
    void shouldThrowWhenResourceToUpdateDoesNotExist() {
        // Arrange
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.empty());
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        UpdateResourceById useCase = new UpdateResourceById(
            resources, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        assertThrows(
            ResourceNotFoundException.class,
            () -> useCase.execute(RESOURCE_ID, new UpdateResourceRequest(Optional.of(ADDRESS), null, null))
        );

        // Assert
        verify(resources).findByIdAndUsername(RESOURCE_ID, USERNAME);
        verifyNoInteractions(resourcePageCache);
    }

    @Test
    void shouldCreateResourceWithAliasTitleAndExpiration() {
        // Arrange
        Instant expiresAt = Instant.now().plusSeconds(3600);
        when(resources.save(any(Resource.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        ResourceDTO result = useCase.execute(new CreateResourceRequest(ADDRESS, "my-alias", " Title ", expiresAt));

        // Assert
        assertThat(result.code()).isEqualTo("my-alias");
        assertThat(result.title()).isEqualTo("Title");
        assertThat(result.expiresAt()).isEqualTo(expiresAt);
        verifyNoInteractions(shortCodeGenerator);
        verify(resourcePageCache).evict(USERNAME);
    }

    @Test
    void shouldNotTryAnotherCodeWhenAliasIsTaken() {
        // Arrange
        when(resources.save(any(Resource.class))).thenThrow(uniqueViolation("unique constraint \"resources_code_key\""));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        assertThrows(
            AliasAlreadyInUseException.class,
            () -> useCase.execute(new CreateResourceRequest(ADDRESS, "my-alias", null, null))
        );

        // Assert
        verify(resources, times(1)).save(any(Resource.class));
        verifyNoInteractions(shortCodeGenerator, resourcePageCache);
    }

    @Test
    void shouldNotSaveResourceWithBlockedDestination() {
        // Arrange
        when(shortCodeGenerator.generate()).thenReturn(CODE);
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        doThrow(new InvalidValueException("blocked")).when(destinationPolicy).requireAllowed(any(Resource.class));
        CreateResource useCase = new CreateResource(
            resources, shortCodeGenerator, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        assertThrows(
            InvalidValueException.class,
            () -> useCase.execute(new CreateResourceRequest(ADDRESS, null, null, null))
        );

        // Assert
        verify(resources, never()).save(any(Resource.class));
    }

    @Test
    void shouldKeepFieldsThatWereNotSentAndRemoveTheEmptyOnes() {
        // Arrange
        Instant expiresAt = Instant.now().plusSeconds(3600);
        Resource resource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        resource.updateTitle("Title");
        resource.updateExpiresAt(expiresAt, TIMESTAMP);
        when(resources.findByIdAndUsername(RESOURCE_ID, USERNAME)).thenReturn(Optional.of(resource));
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
        UpdateResourceById useCase = new UpdateResourceById(
            resources, springAuthenticatedUserService, resourcePageCache, destinationPolicy);

        // Act
        ResourceDTO result = useCase.execute(RESOURCE_ID, new UpdateResourceRequest(null, Optional.empty(), null));

        // Assert
        assertThat(result).isEqualTo(new ResourceDTO(null, CODE, ADDRESS, TIMESTAMP, null, expiresAt, false));
        verify(destinationPolicy, never()).requireAllowed(any(Resource.class));
    }

    @Test
    void shouldThrowWhenResourceByCodeHasExpired() {
        // Arrange
        Resource resource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        resource.updateExpiresAt(TIMESTAMP.plusSeconds(1), TIMESTAMP);
        when(resources.findByCodeValue(CODE)).thenReturn(Optional.of(resource));
        when(destinationPolicy.allows(resource)).thenReturn(true);
        GetResourceByCode useCase = new GetResourceByCode(
            resources, springAuthenticatedUserService, destinationPolicy);

        // Act and Assert
        assertThrows(ResourceExpiredException.class, () -> useCase.execute(CODE));
    }

    @Test
    void shouldNotReturnResourceWithBlockedDestination() {
        // Arrange
        Resource resource = ResourceFactory.makeResource(CODE, ADDRESS, TIMESTAMP, USERNAME);
        when(resources.findByCodeValue(CODE)).thenReturn(Optional.of(resource));
        when(destinationPolicy.allows(resource)).thenReturn(false);
        GetResourceByCode useCase = new GetResourceByCode(
            resources, springAuthenticatedUserService, destinationPolicy);

        // Act and Assert
        assertThat(useCase.execute(CODE)).isEmpty();
    }

    private static DataIntegrityViolationException uniqueViolation(String databaseMessage) {
        // No constraint name, as Hibernate reports it when the database message is not in English.
        return new DataIntegrityViolationException("violation",
            new ConstraintViolationException("violation", new SQLException(databaseMessage, "23505"), null));
    }
}
