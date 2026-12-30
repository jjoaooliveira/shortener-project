package com.jjoaooliveira.shortener.customer.domain;

import java.util.Objects;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @Column(updatable = false, nullable = false)
    private String username;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "name", nullable = false, length = 255))
    private Name name;

    @Embedded
    @AttributeOverride(
        name = "value", 
        column = @Column(name = "email", nullable = false, unique = true, length = 255))
    private Email email;

    Customer() {}

    Customer(String username, Name name, Email email) {
        this.username = Objects.requireNonNull(username);
        this.name = Objects.requireNonNull(name);
        this.email = Objects.requireNonNull(email);
    }

    public String getUsername() {
        return username;
    }

    public String getName() {
        return name.value();
    }

    public void updateName(String newName) {
        this.name = new Name(newName);
    }

    public String getEmail() {
        return email.value();
    }
}
