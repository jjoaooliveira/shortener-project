package com.jjoaooliveira.shortener.click.usecase.user;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

/** Days of a time zone, including the first and the last one. */
record StatisticsPeriod(LocalDate from, LocalDate to, ZoneId timeZone) {
    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 366;
    // Wider than any use, and far from what Java and PostgreSQL cannot represent.
    private static final LocalDate FIRST_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate LAST_DATE = LocalDate.of(2999, 12, 31);

    /** By default, the period ends today and has 30 days. */
    static StatisticsPeriod of(String from, String to, String timeZone, Instant now) {
        ZoneId zone = parseTimeZone(timeZone);
        LocalDate last = to == null ? LocalDate.ofInstant(now, zone) : parseDate("to", to);
        LocalDate first = from == null ? defaultFrom(last) : parseDate("from", from);

        if (first.isAfter(last)) {
            throw new InvalidValueException("from", "Start of the period is after its end");
        }

        if (ChronoUnit.DAYS.between(first, last) >= MAX_DAYS) {
            throw new InvalidValueException("from", "Period has more than " + MAX_DAYS + " days");
        }

        return new StatisticsPeriod(first, last, zone);
    }

    private static LocalDate defaultFrom(LocalDate to) {
        LocalDate from = to.minusDays(DEFAULT_DAYS - 1);
        return from.isBefore(FIRST_DATE) ? FIRST_DATE : from;
    }

    private static LocalDate parseDate(String field, String text) {
        try {
            LocalDate date = LocalDate.parse(text);

            if (!date.isBefore(FIRST_DATE) && !date.isAfter(LAST_DATE)) {
                return date;
            }
        } catch (DateTimeParseException exception) {
            // Refused below, like a date out of range.
        }

        throw new InvalidValueException(field,
            "Date must be in the format yyyy-MM-dd, from " + FIRST_DATE + " to " + LAST_DATE);
    }

    // ZoneId.of would also accept offsets, such as +03:00 and GMT+3.
    private static ZoneId parseTimeZone(String id) {
        if (!ZoneId.getAvailableZoneIds().contains(id)) {
            throw new InvalidValueException("timeZone", "Time zone is not a known IANA identifier");
        }

        return ZoneId.of(id);
    }

    List<LocalDate> days() {
        return from.datesUntil(to.plusDays(1)).toList();
    }

    /**
     * Instant when each day starts, followed by the end of the last one. A day may not have 24 hours or start at
     * midnight, because of daylight saving time.
     */
    Instant[] limits() {
        return Stream.concat(days().stream(), Stream.of(to.plusDays(1)))
            .map(day -> day.atStartOfDay(timeZone).toInstant())
            .toArray(Instant[]::new);
    }
}
