package com.jjoaooliveira.shortener.resource.controller;

import org.springframework.web.bind.annotation.RestController;

import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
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

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;

@RestController
@RequestMapping("/api")
class ResourceRestController {
    private ResourceModelAssembler resourceModelAssembler;
    private PagedResourcesAssembler<ResourceDTO> pagedResourcesAssembler;
    private CreateResource createResource;
    private GetResourceById getResourceById;
    private GetAllResources getAllResources;
    private UpdateResourceById updateResourceById;
    private DeleteResourceById deleteResourceById;

    ResourceRestController(
        ResourceModelAssembler resourceModelAssembler,
        PagedResourcesAssembler<ResourceDTO> pagedResourcesAssembler,
        CreateResource createResource,
        GetResourceById getResourceById,
        GetAllResources getAllResources,
        UpdateResourceById updateResourceAddress,
        DeleteResourceById deleteResourceById
    ) {
        this.resourceModelAssembler = resourceModelAssembler;
        this.pagedResourcesAssembler = pagedResourcesAssembler;
        this.createResource = createResource;
        this.getResourceById = getResourceById;
        this.getAllResources = getAllResources;
        this.updateResourceById = updateResourceAddress;
        this.deleteResourceById = deleteResourceById;
    }

    @GetMapping("/customers/me/resources")
    public PagedModel<EntityModel<ResourceDTO>> getAllResources(
        // Text to find in the title, code or address.
        @RequestParam(required = false) String search,
        @PageableDefault(
            size = 10, 
            sort = "createdAt", 
            direction = Sort.Direction.ASC
        ) Pageable pageable
    ) {
        var response = getAllResources.execute(new GetAllResourcesRequest(search, pageable));
        // By default, the links to the other pages would lose the search.
        var list = linkTo(methodOn(ResourceRestController.class).getAllResources(search, null)).withSelfRel().expand();
        return pagedResourcesAssembler.toModel(response, resourceModelAssembler, list);
    }

    @GetMapping("/resources/{id}")
    public ResponseEntity<EntityModel<ResourceDTO>> getResourceById(
        @PathVariable Long id
    ) {
        var request = new GetResourceByIdRequest(id);
        var response = getResourceById.execute(request)
            .map(resourceModelAssembler::toModel);
        
        return ResponseEntity.of(response);
    }
    
    @PostMapping("/resources")
    public ResponseEntity<EntityModel<ResourceDTO>> createResource(
        @RequestBody CreateResourceRequest request
    ) {
        var response = createResource.execute(request);
        var resourceModel = resourceModelAssembler.toModel(response);
        return ResponseEntity
            .created(URI.create(resourceModel.getRequiredLink("self").getHref()))
            .body(resourceModel);
    }
    

    @PatchMapping("/resources/{id}")
    public ResponseEntity<EntityModel<ResourceDTO>> updateResource(
        @PathVariable Long id,
        @RequestBody UpdateResourceRequest request
    ) {   
        var response = updateResourceById.execute(id, request);
        var resourceModel = resourceModelAssembler.toModel(response);
        return ResponseEntity.ok(resourceModel);
    }

    @DeleteMapping("/resources/{id}")
    public ResponseEntity<?> deleteResource(
        @PathVariable Long id
    ) {
        var request = new DeleteResourceRequest(id);
        deleteResourceById.execute(request);
        return ResponseEntity.noContent().build();
    }
}
