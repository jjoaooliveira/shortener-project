package com.jjoaooliveira.shortener.resource.usecase.user;

import org.springframework.data.domain.Pageable;

/** The search is empty when there is nothing to look for. */
public record GetAllResourcesRequest(String search, Pageable pageable) {

    // Normalized here because the cache key uses it too.
    public GetAllResourcesRequest {
        search = search == null ? "" : search.strip();
    }
}
