package com.jjoaooliveira.shortener.resource.domain;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Title(String value) {
    static final int MAX_LENGTH = 120;

    private static final String FIELD = "title";

    /** Null when there is no text, since the title is optional. */
    static Title of(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String text = value.strip();

        if (text.length() > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "Title value is longer than " + MAX_LENGTH + " characters");
        }

        // PostgreSQL does not store the null character, and the others have no place in a single line.
        if (text.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidValueException(FIELD, "Title value has control characters");
        }

        return new Title(text);
    }
}
