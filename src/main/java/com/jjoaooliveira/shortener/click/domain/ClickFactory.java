package com.jjoaooliveira.shortener.click.domain;

import java.time.Instant;

public class ClickFactory {

    /** Keeps only what the statistics need of the headers, either of which may be null. */
    public static Click makeClick(
        Long resourceId, Instant clickedAt, String referrer, String userAgent, String ownHost
    ) {
        return new Click(resourceId, clickedAt, Referrer.parse(referrer, ownHost), UserAgent.parse(userAgent));
    }
}
