package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.security.access.prepost.PreAuthorize;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

public class GetResourceById extends ResourceUseCase {

    public GetResourceById(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(resources, springAuthenticatedUserService);
    }

    @PreAuthorize("hasAuthority('resource:read')")
    public ResourceDTO execute(final GetResourceByIdRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        final Resource resource = resources
            .findByIdAndUsername(request.id(), username)
            .orElseThrow(ResourceNotFoundException::new);
        
        return ResourceDTO.fromResource(resource);
    }
}
