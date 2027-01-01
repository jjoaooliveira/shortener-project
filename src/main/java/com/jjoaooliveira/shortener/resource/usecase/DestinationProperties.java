package com.jjoaooliveira.shortener.resource.usecase;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Pattern;

/** Domains that links cannot point to, each one with its subdomains. */
@Validated
@ConfigurationProperties("shortener.destination")
public record DestinationProperties(
    // A URL or a wildcard would never match a host, and the domain would stay allowed without notice.
    @DefaultValue List<@Pattern(
        regexp = "([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?\\.)*[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?",
        message = "must be only a domain, such as example.com, with accented names in punycode") String> blockedDomains
) {
}
