package com.jjoaooliveira.shortener.resource.domain;

import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Code(String value) {
    public Code {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Code value is null or blank");
        }
    }
}
