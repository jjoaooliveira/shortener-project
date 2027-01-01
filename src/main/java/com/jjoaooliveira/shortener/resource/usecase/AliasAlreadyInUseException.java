package com.jjoaooliveira.shortener.resource.usecase;

public class AliasAlreadyInUseException extends RuntimeException {

    public AliasAlreadyInUseException(Throwable cause) {
        super("Alias is already in use", cause);
    }
}
