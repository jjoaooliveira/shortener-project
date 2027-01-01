package com.jjoaooliveira.shortener.resource.domain;

import java.util.Optional;
import java.util.stream.Stream;

import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.criteria.Predicate;

public interface Resources extends JpaRepository<Resource, Long>, JpaSpecificationExecutor<Resource> {
    Optional<Resource> findByIdAndUsername(Long id, String username);
    Page<Resource> findByUsername(String username, Pageable pageable);
    int deleteByIdAndUsername(Long id, String username);

    /** Deletes in a single statement, unlike a derived delete, which loads and removes the links one by one. */
    @Modifying
    @Query("DELETE FROM Resource r WHERE r.username = :username")
    int deleteAllByUsername(@Param("username") String username);

    Optional<Resource> findByCodeValue(String code);

    /** Links of one user with the text in the title, code or address, in any case. */
    default Page<Resource> search(String username, String text, Pageable pageable) {
        String pattern = "%" + text.replaceAll("[\\\\%_]", "\\\\$0") + "%";

        return findAll((resource, query, builder) -> {
            // A bound parameter, since literal() would write the text in the SQL.
            var parameter = ((HibernateCriteriaBuilder) builder).value(pattern);
            // Lowered by the database on both sides, so that the same rules apply.
            var lowered = builder.lower(parameter);

            return builder.and(
                builder.equal(resource.get("username"), username),
                builder.or(Stream.of("title", "code", "address")
                    .map(field -> builder.like(
                        builder.lower(resource.get(field).<String>get("value")), lowered, '\\'))
                    .toArray(Predicate[]::new)));
        }, pageable);
    }
}
