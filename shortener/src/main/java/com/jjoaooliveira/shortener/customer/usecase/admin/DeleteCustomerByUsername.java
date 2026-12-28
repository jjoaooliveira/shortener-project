package com.jjoaooliveira.shortener.customer.usecase.admin;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;

@Component
public class DeleteCustomerByUsername extends CustomerUseCase {

    public DeleteCustomerByUsername(Customers customers) {
        super(customers);
    }

    @Transactional
    public boolean execute(final DeleteCustomerByUsernameRequest request) {
        long affectedRows = customers.deleteByUsername(request.username());
        return affectedRows == 0 ? false : true;
    }
}
