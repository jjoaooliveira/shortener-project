package com.jjoaooliveira.shortener.resource.usecase;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jjoaooliveira.shortener.resource.domain.Resource;

/**
 * Blocked means that the link does not redirect because its destination is not allowed.
 * The title and the expiration are null, and absent from the JSON, when the link has none.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceDTO(
    Long id, String code, String address, Instant createdAt, String title, Instant expiresAt,
    boolean blocked
) {

    public static ResourceDTO fromResource(Resource resource, DestinationPolicy destinationPolicy) {
        return new ResourceDTO(
            resource.getId(), 
            resource.getCode(), 
            resource.getAddress(), 
            resource.getCreatedAt(),
            resource.getTitle(),
            resource.getExpiresAt(),
            destinationPolicy.blocks(resource)
        );
    }
}
