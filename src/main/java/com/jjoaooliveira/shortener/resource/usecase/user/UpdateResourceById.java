package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

import jakarta.transaction.Transactional;

@Component
public class UpdateResourceById extends ResourceUseCase {
    public UpdateResourceById(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(resources, springAuthenticatedUserService);
    }

    @PreAuthorize("hasAuthority('resource:update')")
    @CacheEvict(value = "resource:page", allEntries = true)
    @Transactional
    public ResourceDTO execute(final Long id, final UpdateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        Resource resourceToUpdate = resources
            .findByIdAndUsername(id, username)
            .orElseThrow(ResourceNotFoundException::new);
        
        resourceToUpdate.updateAddress(request.address());

        return ResourceDTO.fromResource(resourceToUpdate);
    }
}
