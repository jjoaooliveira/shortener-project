package com.jjoaooliveira.shortener.resource.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Address(String value) {
    static final int MAX_LENGTH = 2048;

    private static final String FIELD = "address";

    public Address {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException(FIELD, "Address value is null or blank");
        }
    }

    // Hibernate loads rows through the canonical constructor, so these rules apply to new values only.
    static Address of(String value) {
        Address address = new Address(value);

        if (value.length() > MAX_LENGTH) {
            throw tooLong();
        }

        if (!address.isHttpUrl()) {
            throw new InvalidValueException(FIELD, "Address value is not an absolute http or https URL");
        }

        // The redirect sends it encoded, where one character can take nine, and headers have a limited size.
        if (URI.create(value).toASCIIString().length() > MAX_LENGTH) {
            throw tooLong();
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

    /** In lower case and without the trailing dot, which names the same host. */
    String host() {
        return URI.create(value).getHost().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
    }

    private static InvalidValueException tooLong() {
        return new InvalidValueException(FIELD, "Address value is longer than " + MAX_LENGTH + " characters");
    }
}
