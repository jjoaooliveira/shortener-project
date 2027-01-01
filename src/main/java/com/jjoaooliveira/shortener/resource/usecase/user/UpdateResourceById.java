package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

import jakarta.transaction.Transactional;

@Component
public class UpdateResourceById extends ResourceUseCase {
    private final ResourcePageCache resourcePageCache;
    private final DestinationPolicy destinationPolicy;

    public UpdateResourceById(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        ResourcePageCache resourcePageCache,
        DestinationPolicy destinationPolicy
    ) {
        super(resources, springAuthenticatedUserService);
        this.resourcePageCache = resourcePageCache;
        this.destinationPolicy = destinationPolicy;
    }

    @PreAuthorize("hasAuthority('resource:update')")
    @Transactional
    public ResourceDTO execute(final Long id, final UpdateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        Resource resourceToUpdate = resources
            .findByIdAndUsername(id, username)
            .orElseThrow(ResourceNotFoundException::new);
        
        // Fields that were not sent are not validated again: an old address may break rules that came later.
        if (request.address() != null) {
            resourceToUpdate.updateAddress(request.address().orElse(null));
            destinationPolicy.requireAllowed(resourceToUpdate);
        }
        if (request.title() != null) {
            resourceToUpdate.updateTitle(request.title().orElse(null));
        }
        if (request.expiresAt() != null) {
            resourceToUpdate.updateExpiresAt(request.expiresAt().orElse(null), Instant.now());
        }
        resourcePageCache.evict(username);

        return ResourceDTO.fromResource(resourceToUpdate, destinationPolicy);
    }
}
