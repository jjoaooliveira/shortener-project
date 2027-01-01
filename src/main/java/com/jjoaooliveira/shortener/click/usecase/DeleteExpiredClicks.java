package com.jjoaooliveira.shortener.click.usecase;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.click.domain.Clicks;

/** Deletes the clicks older than the retention period. */
@Component
public class DeleteExpiredClicks {
    static final int BATCH_SIZE = 10_000;

    private static final Logger LOGGER = LoggerFactory.getLogger(DeleteExpiredClicks.class);

    private final Clicks clicks;
    private final ClickProperties clickProperties;

    public DeleteExpiredClicks(Clicks clicks, ClickProperties clickProperties) {
        this.clicks = clicks;
        this.clickProperties = clickProperties;
    }

    // Counted from the start, and not at a fixed time, when the application could be always off.
    // Not transactional: each batch commits on its own, so that none holds its locks for long.
    @Scheduled(initialDelay = 10, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    public void execute() {
        final Instant limit = Instant.now().minus(clickProperties.retention());
        long total = 0;
        int deleted;

        do {
            deleted = clicks.deleteBatchBefore(limit, BATCH_SIZE);
            total += deleted;
        } while (deleted == BATCH_SIZE);

        if (total > 0) {
            LOGGER.info("{} click(s) deleted after the retention period", total);
        }
    }
}
