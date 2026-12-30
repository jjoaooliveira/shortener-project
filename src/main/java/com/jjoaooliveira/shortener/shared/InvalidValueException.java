package com.jjoaooliveira.shortener.shared;

public class InvalidValueException extends IllegalArgumentException {

    public InvalidValueException(String message) {
        super(message);
    }
}
