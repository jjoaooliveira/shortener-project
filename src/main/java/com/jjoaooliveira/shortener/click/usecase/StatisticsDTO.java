package com.jjoaooliveira.shortener.click.usecase;

import java.time.LocalDate;
import java.util.List;

/**
 * Clicks of a link from one day to another, both included. Everything counts the bots only when includeBots is true,
 * except botClicks, which always has their number.
 */
public record StatisticsDTO(
    LocalDate from, LocalDate to, String timeZone, boolean includeBots,
    long total, long botClicks,
    List<DayClicksDTO> days,
    List<ReferrerClicksDTO> referrers,
    List<BrowserClicksDTO> browsers,
    List<DeviceClicksDTO> devices
) {
}
