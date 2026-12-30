package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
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

    // Not transactional on purpose: PostgreSQL aborts the transaction on a violation, so each save needs its own.
    @PreAuthorize("hasAuthority('resource:create')")
    public ResourceDTO execute(final CreateResourceRequest request) {
        final String username = springAuthenticatedUserService.getUsername();
        final Instant createdAt = Instant.now();

        Resource savedResource = saveWithUniqueCode(request.address(), createdAt, username);
        resourcePageCache.evict(username);

        return ResourceDTO.fromResource(savedResource);
    }

    private Resource saveWithUniqueCode(String address, Instant createdAt, String username) {
        DataIntegrityViolationException lastCollision = null;

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = shortCodeGenerator.generate();

            try {
                return resources.save(ResourceFactory.makeResource(code, address, createdAt, username));
            } catch (DataIntegrityViolationException exception) {
                if (!isCodeCollision(exception)) {
                    throw exception;
                }

                lastCollision = exception;
            }
        }

        throw new ShortCodeUnavailableException(lastCollision);
    }

    // Hibernate only finds the constraint name in English messages, so getConstraintName() is not reliable here.
    private static boolean isCodeCollision(DataIntegrityViolationException exception) {
        return exception.getCause() instanceof ConstraintViolationException violation
            && UNIQUE_VIOLATION.equals(violation.getSQLState())
            && violation.getSQLException().getMessage().contains('"' + CODE_CONSTRAINT + '"');
    }
}
