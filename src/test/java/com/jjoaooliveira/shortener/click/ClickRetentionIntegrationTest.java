package com.jjoaooliveira.shortener.click;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.click.domain.Clicks;
import com.jjoaooliveira.shortener.click.usecase.DeleteExpiredClicks;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;

@IntegrationTest
class ClickRetentionIntegrationTest {
    @Autowired
    private DeleteExpiredClicks deleteExpiredClicks;

    @Autowired
    private Clicks clicks;

    @Autowired
    private Resources resources;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ScheduledTaskHolder scheduledTasks;

    private long link;

    @BeforeEach
    void setUp() {
        String code = UUID.randomUUID().toString();
        link = resources.save(ResourceFactory.makeResource(code, "https://example.com", Instant.now(), "retention"))
            .getId();
    }

    @Test
    void shouldDeleteOnlyTheClicksPastTheDefaultRetention() {
        // Arrange
        insertClick(Duration.ofDays(401));
        insertClick(Duration.ofDays(399));
        insertClick(Duration.ZERO);

        // Act
        deleteExpiredClicks.execute();

        // Assert
        assertThat(countClicks()).isEqualTo(2);
        assertThat(resources.existsById(link)).isTrue();
    }

    @Test
    void shouldDeleteTheOldestUpToTheSizeOfTheBatch() {
        // Arrange: older than any click of the other tests, which share the database.
        Instant now = Instant.now();
        insertClick(Duration.ofDays(20_002));
        insertClick(Duration.ofDays(20_001));
        insertClick(Duration.ofDays(20_000));
        Instant limit = now.minus(Duration.ofDays(19_999));

        // Act and Assert
        assertThat(clicks.deleteBatchBefore(limit, 2)).isEqualTo(2);
        assertThat(countClicks()).isEqualTo(1);
        assertThat(clicks.deleteBatchBefore(limit, 2)).isEqualTo(1);
        assertThat(countClicks()).isZero();
    }

    @Test
    void shouldBeScheduled() {
        assertThat(scheduledTasks.getScheduledTasks())
            .anyMatch(task -> task.toString().contains(DeleteExpiredClicks.class.getName()));
    }

    private void insertClick(Duration age) {
        jdbcTemplate.update(
            "INSERT INTO clicks (resource_id, clicked_at, browser, device_type, bot) VALUES (?, ?, 'OTHER', 'OTHER', false)",
            link, Timestamp.from(Instant.now().minus(age)));
    }

    private long countClicks() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM clicks WHERE resource_id = ?", Long.class, link);
    }
}
