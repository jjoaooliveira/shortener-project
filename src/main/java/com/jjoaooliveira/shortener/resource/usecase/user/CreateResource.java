package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeGenerator;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class CreateResource extends ResourceUseCase {
    private final ShortCodeGenerator shortCodeGenerator;
    private final ResourcePageCache resourcePageCache;

    public CreateResource(
        Resources resources, 
        ShortCodeGenerator shortCodeGenerator,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        ResourcePageCache resourcePageCache
    ) {
        super(resources, springAuthenticatedUserService);
        this.shortCodeGenerator = shortCodeGenerator;
        this.resourcePageCache = resourcePageCache;
    }

    @PreAuthorize("hasAuthority('resource:create')")
    public ResourceDTO execute(final CreateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();
        final Instant createdAt = Instant.now();
        final String code = shortCodeGenerator.generate(); 

        Resource newResource = ResourceFactory.makeResource(code, request.address(), createdAt, username);
        Resource savedResource = resources.save(newResource);
        resourcePageCache.evict(username);
        ResourceDTO response = ResourceDTO.fromResource(savedResource);
        
        return response;
    }
}
