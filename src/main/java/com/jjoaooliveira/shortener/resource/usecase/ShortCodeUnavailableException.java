package com.jjoaooliveira.shortener.resource.usecase;

public class ShortCodeUnavailableException extends RuntimeException {

    public ShortCodeUnavailableException(Throwable cause) {
        super("A unique short code could not be generated, try again later", cause);
    }
}
