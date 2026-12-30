package com.jjoaooliveira.shortener.customer.domain;

public class CustomerFactory {
    public static Customer create(String username, String email, String name) {
        return new Customer(username, Name.of(name), Email.of(email));
    }

    /** For names the user cannot fix before the customer exists, such as those of the identity provider. */
    public static Customer createTruncatingName(String username, String email, String name) {
        return new Customer(username, Name.truncated(name), Email.of(email));
    }
}
