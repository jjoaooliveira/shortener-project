package com.jjoaooliveira.shortener.customer.usecase.admin;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;

public class DeleteCustomerByUsername extends CustomerUseCase {

    public DeleteCustomerByUsername(Customers customers) {
        super(customers);
    }

    public boolean execute(final DeleteCustomerByUsernameRequest request) {
        long affectedRows = customers.deleteByUsername(request.username());
        return affectedRows == 0 ? false : true;
    }
}
