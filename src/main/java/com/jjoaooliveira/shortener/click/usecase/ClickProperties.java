package com.jjoaooliveira.shortener.click.usecase;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * For how long the clicks are kept. The default covers the longest period of the statistics, 366 days.
 * The one-day minimum also rejects a period without a unit, which would be read as milliseconds and delete every click.
 */
@Validated
@ConfigurationProperties("shortener.clicks")
public record ClickProperties(@DefaultValue("400d") @DurationMin(days = 1) Duration retention) {
}
