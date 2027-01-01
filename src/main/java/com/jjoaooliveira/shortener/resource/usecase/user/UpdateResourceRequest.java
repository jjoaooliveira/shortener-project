package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;
import java.util.Optional;

/**
 * Changes only the fields that were sent. A component is null when its field is absent, and empty when the field is
 * null, which removes the title or the expiration. Depends on {@code use-null-for-missing-reference-values}.
 */
public record UpdateResourceRequest(
    Optional<String> address, Optional<String> title, Optional<Instant> expiresAt
) {

}
