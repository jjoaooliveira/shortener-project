package com.jjoaooliveira.shortener.customer.usecase.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class GetCustomer extends AuthenticatedCustomerUseCase {

    public GetCustomer(Customers customers, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(customers, springAuthenticatedUserService);
    }

    @PreAuthorize("hasRole('USER')")
    @Transactional
    public CustomerDTO execute() {
        return CustomerDTO.fromCustomer(findOrCreateCustomer());
    }
}
