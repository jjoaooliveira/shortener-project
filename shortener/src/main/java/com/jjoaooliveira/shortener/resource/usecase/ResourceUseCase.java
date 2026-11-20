package com.jjoaooliveira.shortener.resource.usecase;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

public abstract class ResourceUseCase {
    protected Resources resources;
    protected SpringAuthenticatedUserService springAuthenticatedUserService;

    public ResourceUseCase(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        this.resources = resources;
        this.springAuthenticatedUserService = springAuthenticatedUserService;
    }
}
