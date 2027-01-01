package com.jjoaooliveira.shortener.click.usecase.user;

/** The dates are texts in the ISO format, or null to use the default period. */
public record GetResourceStatisticsRequest(Long id, String from, String to, String timeZone, boolean includeBots) {

}
