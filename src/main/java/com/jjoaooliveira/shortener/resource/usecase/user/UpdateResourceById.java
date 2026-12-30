package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

import jakarta.transaction.Transactional;

@Component
public class UpdateResourceById extends ResourceUseCase {
    private final ResourcePageCache resourcePageCache;

    public UpdateResourceById(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        ResourcePageCache resourcePageCache
    ) {
        super(resources, springAuthenticatedUserService);
        this.resourcePageCache = resourcePageCache;
    }

    @PreAuthorize("hasAuthority('resource:update')")
    @Transactional
    public ResourceDTO execute(final Long id, final UpdateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        Resource resourceToUpdate = resources
            .findByIdAndUsername(id, username)
            .orElseThrow(ResourceNotFoundException::new);
        
        resourceToUpdate.updateAddress(request.address());
        resourcePageCache.evict(username);

        return ResourceDTO.fromResource(resourceToUpdate);
    }
}
