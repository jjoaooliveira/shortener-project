package com.jjoaooliveira.shortener.resource.usecase;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Public address that serves the redirects.
 * Configured instead of taken from the request, whose Host header the client controls.
 */
@Validated
@ConfigurationProperties("shortener")
public record ShortLinkProperties(@DefaultValue("http://localhost:8080") @NotNull URI baseUrl) {

    @AssertTrue(message = "must be an absolute http or https URL with a host and without query or fragment")
    boolean isBaseUrlSupported() {
        return baseUrl == null
            || ("http".equalsIgnoreCase(baseUrl.getScheme()) || "https".equalsIgnoreCase(baseUrl.getScheme()))
            && baseUrl.getHost() != null
            && baseUrl.getRawQuery() == null
            && baseUrl.getRawFragment() == null;
    }

    public String shortUrl(String code) {
        return baseUrl.toString().replaceFirst("/+$", "") + "/" + code;
    }
}
