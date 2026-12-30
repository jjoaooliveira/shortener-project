package com.jjoaooliveira.shortener.resource.usecase.user;

import java.util.Set;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

@Component
public class GetAllResources extends ResourceUseCase {
    // Allow-list: depending on the text, an unknown field fails with different Spring Data and Hibernate exceptions.
    private static final Set<String> TEXT_FIELDS = Set.of("code", "code.value", "address", "address.value");
    private static final Set<String> OTHER_FIELDS = Set.of("id", "createdAt");

    public GetAllResources(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(resources, springAuthenticatedUserService);
    }
    
    @PreAuthorize("hasAuthority('resource:read:list')")
    @Cacheable(
        value = "resource:page",
        condition = "#pageable.paged",
        key = "@resourcePageCache.key(@springAuthenticatedUserService.username, #pageable)"
    )
    public Page<ResourceDTO> execute(Pageable pageable) {
        final String username = springAuthenticatedUserService.getUsername();
        requireSortableFields(pageable.getSort());

        return resources
            .findByUsername(username, pageable)
            .map(ResourceDTO::fromResource);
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
