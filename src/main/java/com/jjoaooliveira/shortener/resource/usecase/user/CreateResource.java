package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.AliasAlreadyInUseException;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeGenerator;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeUnavailableException;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class CreateResource extends ResourceUseCase {
    private static final int MAX_ATTEMPTS = 5;
    // Name PostgreSQL gave to the UNIQUE constraint of resources.code in V2.
    private static final String CODE_CONSTRAINT = "resources_code_key";
    private static final String UNIQUE_VIOLATION = "23505";

    private final ShortCodeGenerator shortCodeGenerator;
    private final ResourcePageCache resourcePageCache;
    private final DestinationPolicy destinationPolicy;

    public CreateResource(
        Resources resources, 
        ShortCodeGenerator shortCodeGenerator,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        ResourcePageCache resourcePageCache,
        DestinationPolicy destinationPolicy
    ) {
        super(resources, springAuthenticatedUserService);
        this.shortCodeGenerator = shortCodeGenerator;
        this.resourcePageCache = resourcePageCache;
        this.destinationPolicy = destinationPolicy;
    }

    // Not transactional on purpose: PostgreSQL aborts the transaction on a violation, so each save needs its own.
    @PreAuthorize("hasAuthority('resource:create')")
    public ResourceDTO execute(final CreateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();
        final Instant createdAt = Instant.now();

        Resource savedResource = request.alias() == null
            ? saveWithUniqueCode(request, createdAt, username)
            : saveWithAlias(request, createdAt, username);
        resourcePageCache.evict(username);

        return ResourceDTO.fromResource(savedResource, destinationPolicy);
    }

    private Resource saveWithAlias(CreateResourceRequest request, Instant createdAt, String username) {
        Resource resource = ResourceFactory.makeResourceWithAlias(
            request.alias(), request.address(), createdAt, username);

        try {
            return resources.save(complete(resource, request, createdAt));
        } catch (DataIntegrityViolationException exception) {
            if (!isCodeCollision(exception)) {
                throw exception;
            }

            throw new AliasAlreadyInUseException(exception);
        }
    }

    private Resource saveWithUniqueCode(CreateResourceRequest request, Instant createdAt, String username) {
        DataIntegrityViolationException lastCollision = null;

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Resource resource = ResourceFactory.makeResource(
                shortCodeGenerator.generate(), request.address(), createdAt, username);

            try {
                return resources.save(complete(resource, request, createdAt));
            } catch (DataIntegrityViolationException exception) {
                if (!isCodeCollision(exception)) {
                    throw exception;
                }

                lastCollision = exception;
            }
        }

        throw new ShortCodeUnavailableException(lastCollision);
    }

    private Resource complete(Resource resource, CreateResourceRequest request, Instant now) {
        destinationPolicy.requireAllowed(resource);
        resource.updateTitle(request.title());
        resource.updateExpiresAt(request.expiresAt(), now);
        return resource;
    }

    // Hibernate only finds the constraint name in English messages, so getConstraintName() is not reliable here.
    private static boolean isCodeCollision(DataIntegrityViolationException exception) {
        return exception.getCause() instanceof ConstraintViolationException violation
            && UNIQUE_VIOLATION.equals(violation.getSQLState())
            && violation.getSQLException().getMessage().contains(CODE_CONSTRAINT);
    }
}
