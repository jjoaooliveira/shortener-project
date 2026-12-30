package com.jjoaooliveira.shortener.security;

import java.util.Optional;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component 
public class SpringAuthenticatedUserService {

    public String getUsername() {
        return getAuthentication().getName();
    }

    /** Text of a token claim, or empty if it is absent or blank, or if the user did not authenticate with a JWT. */
    public Optional<String> getClaim(String name) {
        if (!(getAuthentication() instanceof JwtAuthenticationToken authentication)) {
            return Optional.empty();
        }

        return Optional.ofNullable(authentication.getToken().getClaimAsString(name))
            .filter(value -> !value.isBlank());
    }

    private static Authentication getAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication object is null");
        }

        return authentication;
    }
}
