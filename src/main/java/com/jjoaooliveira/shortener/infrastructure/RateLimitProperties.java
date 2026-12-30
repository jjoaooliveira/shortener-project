package com.jjoaooliveira.shortener.infrastructure;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

/**
 * Requests allowed per client IP in each period.
 * The one-second minimum also rejects a period without a unit, which would be read as milliseconds.
 */
@Validated
@ConfigurationProperties("shortener.rate-limit")
record RateLimitProperties(
    @DefaultValue("50") @Positive long capacity,
    @DefaultValue("1m") @DurationMin(seconds = 1) Duration period
) {
}
