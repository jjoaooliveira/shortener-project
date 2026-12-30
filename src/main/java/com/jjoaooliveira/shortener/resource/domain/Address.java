package com.jjoaooliveira.shortener.resource.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Address(String value) {
    private static final int MAX_LENGTH = 255;

    public Address {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Address value is null or blank");
        }
    }

    // Hibernate loads rows through the canonical constructor, so these rules apply to new values only.
    static Address of(String value) {
        Address address = new Address(value);

        if (value.length() > MAX_LENGTH) {
            throw new InvalidValueException("Address value is longer than " + MAX_LENGTH + " characters");
        }

        if (!address.isHttpUrl()) {
            throw new InvalidValueException("Address value is not an absolute http or https URL");
        }

        return address;
    }

    // Stored values may predate the rules in Address.of, so reads that redirect must check this too.
    boolean isHttpUrl() {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();

            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
