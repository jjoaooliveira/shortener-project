package com.jjoaooliveira.shortener.click.domain;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A visit that was redirected by a link. */
@Entity
@Table(name = "clicks")
public class Click {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Only the id: the link does not need to be loaded to record a visit to it.
    @Column(name = "resource_id", nullable = false, updatable = false)
    private Long resourceId;

    @Column(name = "clicked_at", nullable = false, updatable = false)
    private Instant clickedAt;

    @Column(name = "referrer_host", updatable = false, length = Referrer.MAX_LENGTH)
    private String referrerHost;

    @Enumerated(EnumType.STRING)
    @Column(name = "browser", nullable = false, updatable = false, length = 20)
    private Browser browser;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, updatable = false, length = 20)
    private DeviceType deviceType;

    @Column(name = "bot", nullable = false, updatable = false)
    private boolean bot;

    Click() {}

    Click(Long resourceId, Instant clickedAt, Referrer referrer, UserAgent userAgent) {
        this.resourceId = Objects.requireNonNull(resourceId, "Click resourceId is null");
        this.clickedAt = Objects.requireNonNull(clickedAt, "Click clickedAt is null");
        this.referrerHost = referrer.host();
        this.browser = userAgent.browser();
        this.deviceType = userAgent.deviceType();
        this.bot = userAgent.bot();
    }

    public Long getId() {
        return id;
    }

    public Long getResourceId() {
        return resourceId;
    }

    public Instant getClickedAt() {
        return clickedAt;
    }

    /** Null for a direct visit. */
    public String getReferrerHost() {
        return referrerHost;
    }

    public Browser getBrowser() {
        return browser;
    }

    public DeviceType getDeviceType() {
        return deviceType;
    }

    public boolean isBot() {
        return bot;
    }
}
