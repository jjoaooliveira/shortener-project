package com.jjoaooliveira.shortener.resource.domain;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "resources")
public class Resource {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "code", nullable = false, unique = true, length = Code.MAX_LENGTH))
    private Code code;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "address", nullable = false, length = Address.MAX_LENGTH))
    private Address address;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false, updatable = false)
    private String username;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "title", length = Title.MAX_LENGTH))
    private Title title;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "expires_at"))
    private Expiration expiresAt;

    Resource() {}

    Resource(Code code, Address address, Instant createdAt, String username) {
        this.code = Objects.requireNonNull(code, "Resource code is null");
        this.address = Objects.requireNonNull(address, "Resource address is null");
        this.createdAt = Objects.requireNonNull(createdAt, "Resource createdAt is null");
        this.username = Objects.requireNonNull(username, "Resource username is null");
    }

    Resource(Long id, Code code, Address address, Instant createdAt, String username) {
        this(code, address, createdAt, username);
        this.id = id;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code.value();
    }
    
    public String getAddress() {
        return address.value();
    }

    /** Whether the stored address is safe to redirect to; rows older than the address rules may not be. */
    public boolean hasRedirectableAddress() {
        return address.isHttpUrl();
    }

    /** Host of a {@linkplain #hasRedirectableAddress() redirectable} address. */
    public String getDestinationHost() {
        return address.host();
    }

    public void updateAddress(String newAddress) {
        this.address = Address.of(newAddress);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getUsername() {
        return username;
    }

    /** Null when there is none. */
    public String getTitle() {
        return title == null ? null : title.value();
    }

    /** A null or blank title removes the current one. */
    public void updateTitle(String newTitle) {
        this.title = Title.of(newTitle);
    }

    /** Null when the link does not expire. */
    public Instant getExpiresAt() {
        return expiresAt == null ? null : expiresAt.value();
    }

    /** Null removes the expiration. */
    public void updateExpiresAt(Instant newExpiresAt, Instant now) {
        this.expiresAt = Expiration.of(newExpiresAt, now);
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && expiresAt.hasPassed(now);
    }
}
