package com.jjoaooliveira.shortener.click.usecase;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The host is null, and absent from the JSON, for direct visits. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReferrerClicksDTO(String host, long clicks) {
}
