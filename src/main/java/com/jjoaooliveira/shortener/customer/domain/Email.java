package com.jjoaooliveira.shortener.customer.domain;

import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Email(String value) {
    private static final int MAX_LENGTH = 255;

    Email {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Email value is null or empty");
        }
    }

    // Hibernate loads rows through the canonical constructor, so this rule applies to new values only.
    static Email of(String value) {
        Email email = new Email(value);

        if (value.length() > MAX_LENGTH) {
            throw new InvalidValueException("Email value is longer than " + MAX_LENGTH + " characters");
        }

        return email;
    }
}
