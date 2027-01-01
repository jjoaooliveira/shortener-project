package com.jjoaooliveira.shortener.resource.usecase.user;

import java.util.Optional;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class GetResourceById extends ResourceUseCase {

    private final DestinationPolicy destinationPolicy;

    public GetResourceById(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        DestinationPolicy destinationPolicy
    ) {
        super(resources, springAuthenticatedUserService);
        this.destinationPolicy = destinationPolicy;
    }

    @PreAuthorize("hasAuthority('resource:read')")
    public Optional<ResourceDTO> execute(final GetResourceByIdRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        return resources
            .findByIdAndUsername(request.id(), username)
            .map(resource -> ResourceDTO.fromResource(resource, destinationPolicy));
    }
}
