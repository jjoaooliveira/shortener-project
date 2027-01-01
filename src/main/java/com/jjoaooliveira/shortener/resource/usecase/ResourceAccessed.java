package com.jjoaooliveira.shortener.resource.usecase;

import java.time.Instant;

/**
 * Published when a visitor is redirected by a link. The headers are null when absent, and cut because the visitor
 * chooses their size. They may identify the visitor: do not store or log them.
 */
public record ResourceAccessed(Long resourceId, Instant accessedAt, String referrer, String userAgent) {
    static final int MAX_HEADER_LENGTH = 512;

    public ResourceAccessed {
        referrer = cut(referrer);
        userAgent = cut(userAgent);
    }

    private static String cut(String header) {
        return header == null || header.length() <= MAX_HEADER_LENGTH ? header : header.substring(0, MAX_HEADER_LENGTH);
    }

    /** Without the headers, so that they do not reach a log by accident. */
    @Override
    public String toString() {
        return "ResourceAccessed[resourceId=" + resourceId + ", accessedAt=" + accessedAt + "]";
    }
}
