package com.jjoaooliveira.shortener.customer.usecase.user;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.customer.domain.Customer;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.CustomerNotFoundException;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

import jakarta.transaction.Transactional;

@Component
public class UpdateCustomer extends CustomerUseCase {
    private SpringAuthenticatedUserService springAuthenticatedUserService;

    public UpdateCustomer(Customers customers, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(customers);
        this.springAuthenticatedUserService = springAuthenticatedUserService;
    }

    @PreAuthorize("hasRole('USER')")
    @CacheEvict(value = "customers", allEntries = true)
    @Transactional
    public CustomerDTO execute(UpdateCustomerRequest request) {
        final String username = springAuthenticatedUserService.getUsername();

        Customer customer = customers.findByUsername(username)
            .orElseThrow(() -> new CustomerNotFoundException(username));

        customer.updateName(request.name());
        return CustomerDTO.fromCustomer(customer);
    }
}
