package com.jjoaooliveira.shortener.resource.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.HateoasPageableHandlerMethodArgumentResolver;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.hateoas.MediaTypes;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ShortLinkProperties;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResource;
import com.jjoaooliveira.shortener.resource.usecase.user.CreateResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.DeleteResourceRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResources;
import com.jjoaooliveira.shortener.resource.usecase.user.GetAllResourcesRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceByIdRequest;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceById;
import com.jjoaooliveira.shortener.resource.usecase.user.UpdateResourceRequest;

@ExtendWith(MockitoExtension.class)
class ResourceRestControllerTest {
    private static final Long RESOURCE_ID = 1L;
    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T10:15:30Z");
    private static final String ADDRESS = "https://example.com";
    private static final ResourceDTO RESOURCE =
        new ResourceDTO(RESOURCE_ID, "Ab12Cd34", ADDRESS, TIMESTAMP, null, null, false);

    @Mock
    private CreateResource createResource;

    @Mock
    private GetResourceById getResourceById;

    @Mock
    private GetAllResources getAllResources;

    @Mock
    private UpdateResourceById updateResourceById;

    @Mock
    private DeleteResourceById deleteResourceById;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceRestController controller = new ResourceRestController(
            new ResourceModelAssembler(new ShortLinkProperties(URI.create("https://sho.rt"))),
            new PagedResourcesAssembler<>(new HateoasPageableHandlerMethodArgumentResolver(), null),
            createResource,
            getResourceById,
            getAllResources,
            updateResourceById,
            deleteResourceById
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build();
    }

    @Test
    void shouldGetAllResourcesAsPagedModel() throws Exception {
        // Arrange
        when(getAllResources.execute(any(GetAllResourcesRequest.class)))
            .thenReturn(new PageImpl<>(List.of(RESOURCE), PageRequest.of(0, 10), 1));

        // Act
        var result = mockMvc.perform(get("/api/customers/me/resources")
            .param("page", "0")
            .param("size", "10")
            .accept(MediaTypes.HAL_JSON));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaTypes.HAL_JSON))
            .andExpect(jsonPath("$.page.size").value(10))
            .andExpect(jsonPath("$.page.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].links[?(@.rel == 'self')].href").value("http://localhost/api/resources/1"))
            .andExpect(jsonPath("$.content[0].links[?(@.rel == 'short')].href").value("https://sho.rt/Ab12Cd34"));
        ArgumentCaptor<GetAllResourcesRequest> requestCaptor = ArgumentCaptor.forClass(GetAllResourcesRequest.class);
        verify(getAllResources).execute(requestCaptor.capture());
        Pageable pageable = requestCaptor.getValue().pageable();
        assertThat(requestCaptor.getValue().search()).isEmpty();
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort().getOrderFor("createdAt").getDirection())
            .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void shouldGetResourceById() throws Exception {
        // Arrange
        when(getResourceById.execute(new GetResourceByIdRequest(RESOURCE_ID)))
            .thenReturn(Optional.of(RESOURCE));

        // Act
        var result = mockMvc.perform(get("/api/resources/{id}", RESOURCE_ID)
            .accept(MediaTypes.HAL_JSON));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(RESOURCE_ID))
            .andExpect(jsonPath("$.code").value("Ab12Cd34"))
            .andExpect(jsonPath("$.address").value(ADDRESS))
            .andExpect(jsonPath("$.links[?(@.rel == 'short')].href").value("https://sho.rt/Ab12Cd34"));
        verify(getResourceById).execute(new GetResourceByIdRequest(RESOURCE_ID));
    }

    @Test
    void shouldReturnNotFoundWhenResourceByIdDoesNotExist() throws Exception {
        // Arrange
        when(getResourceById.execute(new GetResourceByIdRequest(RESOURCE_ID)))
            .thenReturn(Optional.empty());

        // Act
        var result = mockMvc.perform(get("/api/resources/{id}", RESOURCE_ID));

        // Assert
        result.andExpect(status().isNotFound());
        verify(getResourceById).execute(new GetResourceByIdRequest(RESOURCE_ID));
    }

    @Test
    void shouldCreateResourceAndReturnLocation() throws Exception {
        // Arrange
        when(createResource.execute(new CreateResourceRequest(ADDRESS, null, null, null))).thenReturn(RESOURCE);

        // Act
        var result = mockMvc.perform(post("/api/resources")
            .contentType("application/json")
            .accept(MediaTypes.HAL_JSON)
            .content("{\"address\":\"" + ADDRESS + "\"}"));

        // Assert
        result.andExpect(status().isCreated())
            .andExpect(header().string("Location", "http://localhost/api/resources/1"))
            .andExpect(jsonPath("$.id").value(RESOURCE_ID))
            .andExpect(jsonPath("$.code").value("Ab12Cd34"))
            .andExpect(jsonPath("$.address").value(ADDRESS))
            .andExpect(jsonPath("$.links[?(@.rel == 'short')].href").value("https://sho.rt/Ab12Cd34"));
        verify(createResource).execute(new CreateResourceRequest(ADDRESS, null, null, null));
    }

    @Test
    void shouldUpdateResource() throws Exception {
        // Arrange
        String updatedAddress = "https://example.com/updated";
        UpdateResourceRequest request = new UpdateResourceRequest(
            Optional.of(updatedAddress), Optional.empty(), Optional.empty());
        ResourceDTO updatedResource =
            new ResourceDTO(RESOURCE_ID, "Ab12Cd34", updatedAddress, TIMESTAMP, null, null, false);
        when(updateResourceById.execute(RESOURCE_ID, request)).thenReturn(updatedResource);

        // Act
        var result = mockMvc.perform(patch("/api/resources/{id}", RESOURCE_ID)
            .contentType("application/json")
            .accept(MediaTypes.HAL_JSON)
            .content("{\"address\":\"" + updatedAddress + "\",\"title\":null,\"expiresAt\":null}"));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(RESOURCE_ID))
            .andExpect(jsonPath("$.address").value(updatedAddress))
            .andExpect(jsonPath("$.links[?(@.rel == 'short')].href").value("https://sho.rt/Ab12Cd34"));
        verify(updateResourceById).execute(RESOURCE_ID, request);
    }

    @Test
    void shouldDeleteResource() throws Exception {
        // Arrange
        Long resourceId = RESOURCE_ID;

        // Act
        var result = mockMvc.perform(delete("/api/resources/{id}", resourceId));

        // Assert
        result.andExpect(status().isNoContent())
            .andExpect(content().string(""));
        verify(deleteResourceById).execute(new DeleteResourceRequest(resourceId));
    }
}
