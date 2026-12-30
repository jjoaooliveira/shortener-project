package com.jjoaooliveira.shortener.customer.usecase.user;

import com.jjoaooliveira.shortener.customer.domain.Customer;
import com.jjoaooliveira.shortener.customer.domain.CustomerFactory;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerNotFoundException;
import com.jjoaooliveira.shortener.customer.usecase.CustomerUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

/** Base of the use cases that act on the customer of the current token, who is created on first access. */
abstract class AuthenticatedCustomerUseCase extends CustomerUseCase {
    private final SpringAuthenticatedUserService springAuthenticatedUserService;

    AuthenticatedCustomerUseCase(
        Customers customers,
        SpringAuthenticatedUserService springAuthenticatedUserService
    ) {
        super(customers);
        this.springAuthenticatedUserService = springAuthenticatedUserService;
    }

    /** Requires a transaction. An existing customer is never overwritten with token data. */
    protected Customer findOrCreateCustomer() {
        final String username = springAuthenticatedUserService.getUsername();

        return customers.findByUsername(username).orElseGet(() -> {
            // A concurrent first access may win the insert, so the stored row is read back in either case.
            customers.insertIfAbsent(customerFromToken(username));

            return customers.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException(username));
        });
    }

    private Customer customerFromToken(String username) {
        String email = springAuthenticatedUserService.getClaim("email")
            .orElseThrow(() -> new InvalidValueException("Token has no email claim"));
        String name = springAuthenticatedUserService.getClaim("name")
            .or(() -> springAuthenticatedUserService.getClaim("preferred_username"))
            .orElse(email);

        return CustomerFactory.createTruncatingName(username, email, name);
    }
}
