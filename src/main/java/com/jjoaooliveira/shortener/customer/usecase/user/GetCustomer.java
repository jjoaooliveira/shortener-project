package com.jjoaooliveira.shortener.customer.usecase.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.CustomerNotFoundException;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class GetCustomer extends CustomerUseCase {
    private SpringAuthenticatedUserService springAuthenticatedUserService;

    public GetCustomer(Customers customers, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(customers);
        this.springAuthenticatedUserService = springAuthenticatedUserService;
    }

    @PreAuthorize("hasRole('USER')")
    public CustomerDTO execute() {
        final String username = springAuthenticatedUserService.getUsername();

        return customers.findByUsername(username)
                .map(CustomerDTO::fromCustomer)
                .orElseThrow(() -> new CustomerNotFoundException(username));
    }
}
