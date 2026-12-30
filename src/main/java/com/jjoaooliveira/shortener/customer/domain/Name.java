package com.jjoaooliveira.shortener.customer.domain;

import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable 
record Name(String value) {
    private static final int MAX_LENGTH = 255;

    Name {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Name value is null or blank");
        }
    }

    // Hibernate loads rows through the canonical constructor, so this rule applies to new values only.
    static Name of(String value) {
        Name name = new Name(value);

        if (value.length() > MAX_LENGTH) {
            throw new InvalidValueException("Name value is longer than " + MAX_LENGTH + " characters");
        }

        return name;
    }
}
