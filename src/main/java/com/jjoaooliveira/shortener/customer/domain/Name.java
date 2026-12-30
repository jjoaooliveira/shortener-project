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

    /** Shortens a value that is too long instead of rejecting it. */
    static Name truncated(String value) {
        String text = new Name(value).value().strip();

        if (text.length() > MAX_LENGTH) {
            // Half of a surrogate pair is not valid text and the database would reject it.
            int end = Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
            text = text.substring(0, end);
        }

        return of(text);
    }
}
