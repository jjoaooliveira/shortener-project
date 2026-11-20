package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

public class GetAllResources extends ResourceUseCase {
    public GetAllResources(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(resources, springAuthenticatedUserService);
    }
    
    @PreAuthorize("hasAuthority('resource:read:list')")
    @Cacheable(
        value = "resources", 
        key = "{#username, #pageable.pageNumber, #pageable.pageSize, #pageable.sort}"
    )
    public Page<ResourceDTO> execute(Pageable pageable) {
        final String username = springAuthenticatedUserService.getUsername();

        return resources
            .findByUsername(username, pageable)
            .map(ResourceDTO::fromResource);
    }
}
