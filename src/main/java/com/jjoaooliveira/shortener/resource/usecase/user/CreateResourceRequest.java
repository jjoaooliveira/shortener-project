package com.jjoaooliveira.shortener.resource.usecase.user;

import java.time.Instant;

/** Only the address is required. Without an alias, the code is generated. */
public record CreateResourceRequest(String address, String alias, String title, Instant expiresAt) {

}
