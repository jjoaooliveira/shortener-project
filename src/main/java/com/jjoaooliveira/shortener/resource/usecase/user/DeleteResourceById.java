package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

import jakarta.transaction.Transactional;

@Component
public class DeleteResourceById extends ResourceUseCase {

    private final ResourcePageCache resourcePageCache;

    public DeleteResourceById(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        ResourcePageCache resourcePageCache
    ) {
        super(resources, springAuthenticatedUserService);
        this.resourcePageCache = resourcePageCache;
    }
    
    @PreAuthorize("hasAuthority('resource:delete')")
    @Transactional
    public void execute(final DeleteResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();
        final int deletedRows = resources.deleteByIdAndUsername(request.id(), username);

        if (deletedRows == 0) {
            throw new ResourceNotFoundException();
        }

        resourcePageCache.evict(username);
    }
}
