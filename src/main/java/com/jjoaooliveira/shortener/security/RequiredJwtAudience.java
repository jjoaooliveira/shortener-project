package com.jjoaooliveira.shortener.security;

import java.util.List;

import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.stereotype.Component;

/** Stops the startup without an audience: Spring Boot would skip the audience validation without a warning. */
@Component
class RequiredJwtAudience {

    RequiredJwtAudience(OAuth2ResourceServerProperties properties) {
        List<String> audiences = properties.getJwt().getAudiences();

        if (audiences == null || audiences.isEmpty() || audiences.stream().anyMatch(String::isBlank)) {
            throw new IllegalStateException(
                "The JWT audience is empty. Set JWT_AUDIENCE or remove it to use the default.");
        }
    }
}
