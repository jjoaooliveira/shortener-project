package com.jjoaooliveira.shortener.resource.usecase;

public class ResourceExpiredException extends RuntimeException {

    public ResourceExpiredException() {
        super("Resource has expired");
    }
}
