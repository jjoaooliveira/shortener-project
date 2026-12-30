package com.jjoaooliveira.shortener.customer.usecase.admin;

import java.util.Optional;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;

@Component
public class GetCustomerByUsername extends CustomerUseCase {

    public GetCustomerByUsername(Customers customers) {
        super(customers);
    }
    
    @PreAuthorize("hasRole('ADMIN')")
    @Cacheable(value = "customers", key = "#request.username", unless = "#result == null")
    public Optional<CustomerDTO> execute(final GetCustomerByUsernameRequest request) {
        return customers.findByUsername(request.username())
            .map(CustomerDTO::fromCustomer);
    }
}
