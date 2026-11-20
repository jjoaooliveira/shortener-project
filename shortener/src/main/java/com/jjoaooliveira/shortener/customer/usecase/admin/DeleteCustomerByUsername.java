package com.jjoaooliveira.shortener.customer.usecase.admin;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;

public class DeleteCustomerByUsername extends CustomerUseCase {

    public DeleteCustomerByUsername(Customers customers) {
        super(customers);
    }
}
