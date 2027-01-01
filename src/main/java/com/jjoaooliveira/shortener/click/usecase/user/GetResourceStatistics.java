package com.jjoaooliveira.shortener.click.usecase.user;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.jjoaooliveira.shortener.click.domain.Browser;
import com.jjoaooliveira.shortener.click.domain.Clicks;
import com.jjoaooliveira.shortener.click.domain.DeviceType;
import com.jjoaooliveira.shortener.click.usecase.BrowserClicksDTO;
import com.jjoaooliveira.shortener.click.usecase.DayClicksDTO;
import com.jjoaooliveira.shortener.click.usecase.DeviceClicksDTO;
import com.jjoaooliveira.shortener.click.usecase.ReferrerClicksDTO;
import com.jjoaooliveira.shortener.click.usecase.StatisticsDTO;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceUseCase;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;

@Component
public class GetResourceStatistics extends ResourceUseCase {
    private static final int TIMEOUT_SECONDS = 10;

    private final Clicks clicks;

    public GetResourceStatistics(
        Resources resources,
        SpringAuthenticatedUserService springAuthenticatedUserService,
        Clicks clicks
    ) {
        super(resources, springAuthenticatedUserService);
        this.clicks = clicks;
    }

    // Repeatable read: every query sees the same clicks, so the total matches each list.
    @PreAuthorize("hasAuthority('resource:read')")
    // The timeout frees the connection, which the redirects also need, if a link has too many clicks.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = TIMEOUT_SECONDS)
    public StatisticsDTO execute(final GetResourceStatisticsRequest request) {
        final var period = StatisticsPeriod.of(request.from(), request.to(), request.timeZone(), Instant.now());
        final String username = springAuthenticatedUserService.getUsername();
        final Long id = resources.findByIdAndUsername(request.id(), username)
            .orElseThrow(ResourceNotFoundException::new)
            .getId();

        final boolean includeBots = request.includeBots();
        final Instant[] limits = period.limits();
        final Instant start = limits[0];
        final Instant end = limits[limits.length - 1];

        final long[] clicksByDay = new long[limits.length - 1];
        long botClicks = 0;
        for (var count : clicks.countByInterval(id, start, end, limits)) {
            if (count.getBot()) {
                botClicks += count.getClicks();
            }
            if (includeBots || !count.getBot()) {
                clicksByDay[count.getInterval() - 1] += count.getClicks();
            }
        }

        final var dates = period.days();
        final List<DayClicksDTO> days = IntStream.range(0, clicksByDay.length)
            .mapToObj(day -> new DayClicksDTO(dates.get(day), clicksByDay[day]))
            .toList();

        return new StatisticsDTO(
            period.from(),
            period.to(),
            period.timeZone().getId(),
            includeBots,
            days.stream().mapToLong(DayClicksDTO::clicks).sum(),
            botClicks,
            days,
            clicks.countByReferrerHost(id, start, end, includeBots).stream()
                .map(count -> new ReferrerClicksDTO(count.getName(), count.getClicks()))
                .toList(),
            clicks.countByBrowser(id, start, end, includeBots).stream()
                .map(count -> new BrowserClicksDTO(Browser.valueOf(count.getName()), count.getClicks()))
                .toList(),
            clicks.countByDeviceType(id, start, end, includeBots).stream()
                .map(count -> new DeviceClicksDTO(DeviceType.valueOf(count.getName()), count.getClicks()))
                .toList()
        );
    }
}
