package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceExpiredException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class GetResourceByCode extends ResourceUseCase {
    private final DestinationPolicy destinationPolicy;

    public GetResourceByCode(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        DestinationPolicy destinationPolicy
    ) {
        super(resources, springAuthenticatedUserService);
        this.destinationPolicy = destinationPolicy;
    }
    
    /** Empty also when the destination is not allowed, even if the link is older than the rule. */
    public Optional<ResourceDTO> execute(String code) {
        Optional<Resource> resource = resources.findByCodeValue(code)
            .filter(Resource::hasRedirectableAddress)
            .filter(destinationPolicy::allows);

        if (resource.isPresent() && resource.get().isExpired(Instant.now())) {
            throw new ResourceExpiredException();
        }

        return resource.map(found -> ResourceDTO.fromResource(found, destinationPolicy));
    }
}
