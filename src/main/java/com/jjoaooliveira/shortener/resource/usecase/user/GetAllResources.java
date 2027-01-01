package com.jjoaooliveira.shortener.resource.usecase.user;

import java.util.Set;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.DestinationPolicy;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

@Component
public class GetAllResources extends ResourceUseCase {
    // Allow-list: depending on the text, an unknown field fails with different Spring Data and Hibernate exceptions.
    private static final Set<String> TEXT_FIELDS = Set.of("code", "code.value", "address", "address.value", "title", "title.value");
    private static final Set<String> OTHER_FIELDS = Set.of("id", "createdAt", "expiresAt", "expiresAt.value");
    private static final int MAX_SEARCH_LENGTH = 255;

    private final DestinationPolicy destinationPolicy;

    public GetAllResources(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        DestinationPolicy destinationPolicy
    ) {
        super(resources, springAuthenticatedUserService);
        this.destinationPolicy = destinationPolicy;
    }
    
    @PreAuthorize("hasAuthority('resource:read:list')")
    @Cacheable(
        value = "resource:page",
        condition = "#request.pageable.paged",
        key = "@resourcePageCache.key(@springAuthenticatedUserService.username, #request.search, #request.pageable)"
    )
    public Page<ResourceDTO> execute(GetAllResourcesRequest request) {
        final String username = springAuthenticatedUserService.getUsername();
        final Pageable pageable = request.pageable();
        requireSortableFields(pageable.getSort());
        requireSearchableText(request.search());

        Page<Resource> page = request.search().isEmpty()
            ? resources.findByUsername(username, pageable)
            : resources.search(username, request.search(), pageable);

        return page.map(resource -> ResourceDTO.fromResource(resource, destinationPolicy));
    }

    private static void requireSearchableText(String text) {
        // PostgreSQL rejects the null character.
        if (text.length() > MAX_SEARCH_LENGTH || text.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidValueException("search",
                "Search must have up to " + MAX_SEARCH_LENGTH + " characters, none of them a control character");
        }
    }

    private static void requireSortableFields(Sort sort) {
        if (!sort.stream().allMatch(GetAllResources::isSupported)) {
            throw new InvalidValueException("Sort field is not supported");
        }
    }

    // Ignoring case applies upper() to the field, which Hibernate only accepts for text.
    private static boolean isSupported(Sort.Order order) {
        return TEXT_FIELDS.contains(order.getProperty())
            || OTHER_FIELDS.contains(order.getProperty()) && !order.isIgnoreCase();
    }
}
