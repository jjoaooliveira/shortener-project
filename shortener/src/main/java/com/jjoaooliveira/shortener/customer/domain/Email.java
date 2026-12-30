package com.jjoaooliveira.shortener.customer.domain;

import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Email(String value) {
    Email {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Email value is null or empty");
        }
    }
}
