package com.jjoaooliveira.shortener.customer.usecase.admin;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;

@Component
public class DeleteCustomerByUsername extends CustomerUseCase {

    private final Resources resources;
    private final ResourcePageCache resourcePageCache;

    public DeleteCustomerByUsername(
        Customers customers,
        Resources resources,
        ResourcePageCache resourcePageCache
    ) {
        super(customers);
        this.resources = resources;
        this.resourcePageCache = resourcePageCache;
    }

    /** Returns whether anything was deleted. A user may own links without ever having become a customer. */
    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(value = "customers", key = "#request.username()")
    @Transactional
    public boolean execute(final DeleteCustomerByUsernameRequest request) {
        final String username = request.username();
        final int deletedLinks = resources.deleteAllByUsername(username);
        final long deletedCustomers = customers.deleteByUsername(username);

        resourcePageCache.evict(username);

        return deletedLinks > 0 || deletedCustomers > 0;
    }
}
