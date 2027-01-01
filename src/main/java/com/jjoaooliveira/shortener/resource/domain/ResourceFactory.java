package com.jjoaooliveira.shortener.resource.domain;

import java.time.Instant;

public class ResourceFactory {
    public static Resource makeResource(String code, String address, Instant createdAt, String customerId) {
        return new Resource(
            new Code(code), 
            Address.of(address), 
            createdAt,
            customerId
        );
    }

    public static Resource makeResourceWithAlias(String alias, String address, Instant createdAt, String customerId) {
        return new Resource(
            Code.ofAlias(alias), 
            Address.of(address), 
            createdAt,
            customerId
        );
    }
}
