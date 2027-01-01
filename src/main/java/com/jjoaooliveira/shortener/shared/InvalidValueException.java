package com.jjoaooliveira.shortener.shared;

import java.util.Optional;

public class InvalidValueException extends IllegalArgumentException {
    private final String field;

    public InvalidValueException(String message) {
        this(null, message);
    }

    /** The field is the one of the request that was refused, by the name the client used. */
    public InvalidValueException(String field, String message) {
        super(message);
        this.field = field;
    }

    public Optional<String> getField() {
        return Optional.ofNullable(field);
    }
}
