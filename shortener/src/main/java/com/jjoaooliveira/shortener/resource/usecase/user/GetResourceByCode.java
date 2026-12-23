package com.jjoaooliveira.shortener.resource.usecase.user;

import java.util.Optional;

import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

public class GetResourceByCode extends ResourceUseCase {
    public GetResourceByCode(Resources resources, SpringAuthenticatedUserService springAuthenticatedUserService) {
        super(resources, springAuthenticatedUserService);
    }
    
    public Optional<ResourceDTO> execute(String code) {
        return resources.findByCode(code)
        .map(ResourceDTO::fromResource);
    }
}
