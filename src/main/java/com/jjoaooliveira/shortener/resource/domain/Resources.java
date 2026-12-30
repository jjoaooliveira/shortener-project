package com.jjoaooliveira.shortener.resource.domain;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface Resources extends JpaRepository<Resource, Long> {
    Optional<Resource> findByIdAndUsername(Long id, String username);
    Page<Resource> findByUsername(String username, Pageable pageable);
    int deleteByIdAndUsername(Long id, String username);

    /** Deletes in a single statement, unlike a derived delete, which loads and removes the links one by one. */
    @Modifying
    @Query("DELETE FROM Resource r WHERE r.username = :username")
    int deleteAllByUsername(@Param("username") String username);

    Optional<Resource> findByCodeValue(String code);
}
