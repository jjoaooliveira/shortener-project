package com.jjoaooliveira.shortener.resource.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

import jakarta.persistence.Embeddable;

@Embeddable
record Code(String value) {
    static final int MAX_LENGTH = 50;

    private static final String ALIAS_FIELD = "alias";
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_-]{3," + MAX_LENGTH + "}");
    // Paths of one segment used by the application or the proxy, or likely to be, and names that would mislead people.
    private static final Set<String> RESERVED = Set.of(
        "account", "actuator", "admin", "api", "app", "assets", "auth", "docs", "error", "health", "login", "logout",
        "metrics", "oauth2", "register", "settings", "static", "status", "swagger-ui", "well-known");

    public Code {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new InvalidValueException("Code value is null or blank");
        }
    }

    /** A code chosen by the user, unlike the generated ones. */
    static Code ofAlias(String value) {
        if (value == null || !ALIAS.matcher(value).matches()) {
            throw new InvalidValueException(ALIAS_FIELD,
                "Alias must have 3 to " + MAX_LENGTH + " letters, digits, hyphens or underscores");
        }

        if (RESERVED.contains(value.toLowerCase(Locale.ROOT))) {
            throw new InvalidValueException(ALIAS_FIELD, "Alias is reserved");
        }

        return new Code(value);
    }
}
