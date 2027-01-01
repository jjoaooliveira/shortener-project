package com.jjoaooliveira.shortener.resource.domain;

import java.time.Instant;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Expiration(Instant value) {
    private static final String FIELD = "expiresAt";
    // Far beyond any use, and within what PostgreSQL stores.
    private static final Instant LIMIT = Instant.parse("9999-12-31T23:59:59Z");

    /** Null when there is no date, since the expiration is optional. */
    static Expiration of(Instant value, Instant now) {
        if (value == null) {
            return null;
        }

        if (!value.isAfter(now)) {
            throw new InvalidValueException(FIELD, "Expiration is not in the future");
        }

        if (value.isAfter(LIMIT)) {
            throw new InvalidValueException(FIELD, "Expiration is too far in the future");
        }

        return new Expiration(value);
    }

    boolean hasPassed(Instant now) {
        return !value.isAfter(now);
    }
}
