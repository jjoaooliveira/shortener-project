package com.jjoaooliveira.shortener.customer.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface Customers extends JpaRepository<Customer, String> {
    Optional<Customer> findByUsername(String username);
    long deleteByUsername(String username);

    /** Unlike {@code save}, neither fails nor aborts the transaction when the username already exists. */
    @Modifying
    @Query(nativeQuery = true, value = """
        INSERT INTO customers (username, name, email)
        VALUES (:#{#customer.username}, :#{#customer.name}, :#{#customer.email})
        ON CONFLICT (username) DO NOTHING
        """)
    int insertIfAbsent(@Param("customer") Customer customer);
}
