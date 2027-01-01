package com.jjoaooliveira.shortener.click.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

class StatisticsPeriodTest {
    // Still December 31 in Brazil.
    private static final Instant NOW = Instant.parse("2027-01-01T01:00:00Z");

    @ParameterizedTest
    @CsvSource({
        ", , UTC, 2026-12-03, 2027-01-01",
        ", , America/Sao_Paulo, 2026-12-02, 2026-12-31",
        "2026-12-20, , UTC, 2026-12-20, 2027-01-01",
        ", 2026-06-30, UTC, 2026-06-01, 2026-06-30",
        ", 2000-01-02, UTC, 2000-01-01, 2000-01-02",
        "2024-01-01, 2024-12-31, UTC, 2024-01-01, 2024-12-31"
    })
    void shouldResolveThePeriod(String from, String to, String timeZone, LocalDate first, LocalDate last) {
        // Act
        var period = StatisticsPeriod.of(from, to, timeZone, NOW);

        // Assert
        assertThat(period.from()).isEqualTo(first);
        assertThat(period.to()).isEqualTo(last);
    }

    @ParameterizedTest
    @CsvSource({
        "from, 2026-13-01, , UTC",
        "from, '', , UTC",
        "from, +999999999-12-31, , UTC",
        "from, 1999-12-31, 2000-01-01, UTC",
        "to, , 2026-02-30, UTC",
        "to, , 3000-01-01, UTC",
        "to, , 01/02/2026, UTC",
        "from, 2026-02-02, 2026-02-01, UTC",
        "from, 2027-01-02, , UTC",
        "from, 2024-01-01, 2025-01-01, UTC",
        "timeZone, , , America/Nowhere",
        "timeZone, , , +03:00",
        "timeZone, , , ''"
    })
    void shouldRefuseInvalidPeriod(String field, String from, String to, String timeZone) {
        // Act and Assert
        assertThatExceptionOfType(InvalidValueException.class)
            .isThrownBy(() -> StatisticsPeriod.of(from, to, timeZone, NOW))
            .satisfies(exception -> assertThat(exception.getField()).contains(field));
    }

    @Test
    void shouldFollowDaylightSavingTime() {
        // Arrange: in 2018, the clocks of Sao Paulo skipped the midnight of November 4.
        var skippedMidnight = StatisticsPeriod.of("2018-11-03", "2018-11-04", "America/Sao_Paulo", NOW);
        var longDay = StatisticsPeriod.of("2026-11-01", "2026-11-01", "America/New_York", NOW);

        // Act and Assert
        assertThat(skippedMidnight.limits()).containsExactly(
            Instant.parse("2018-11-03T03:00:00Z"),
            Instant.parse("2018-11-04T03:00:00Z"),
            Instant.parse("2018-11-05T02:00:00Z"));
        assertThat(Duration.between(longDay.limits()[0], longDay.limits()[1])).hasHours(25);
    }

    @Test
    void shouldGiveNoTimeToADayThatDidNotExist() {
        // Act: Samoa went from December 29 to 31.
        var limits = StatisticsPeriod.of("2011-12-29", "2011-12-31", "Pacific/Apia", NOW).limits();

        // Assert
        assertThat(limits).hasSize(4).isSorted();
        assertThat(limits[1]).isEqualTo(limits[2]);
    }
}
