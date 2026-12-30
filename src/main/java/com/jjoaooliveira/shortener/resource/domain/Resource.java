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
        column = @Column(name = "code", nullable = false, unique = true, length = 8))
    private Code code;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "address", nullable = false))
    @Column(nullable = false)
    private Address address;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false, updatable = false)
    private String username;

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

    public void updateAddress(String newAddress) {
        this.address = Address.of(newAddress);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getUsername() {
        return username;
    }
}
