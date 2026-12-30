package com.jjoaooliveira.shortener.customer.domain;

import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable 
record Name(String value) {
    Name {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Name value is null or blank");
        }
    }
}
