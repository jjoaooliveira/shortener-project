package com.jjoaooliveira.shortener.click.usecase;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.usecase.ResourceAccessed;

import jakarta.annotation.PreDestroy;

/**
 * Records the clicks outside the request. Losing a click is acceptable; delaying or breaking a redirect is not.
 * The executor is not a bean, because Spring Boot would then stop creating its default one.
 */
@Component
class ClickListener {
    static final int QUEUE_CAPACITY = 1000;
    // A single thread, to take at most one database connection from the requests.
    static final int THREADS = 1;

    private static final Logger LOGGER = LoggerFactory.getLogger(ClickListener.class);
    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);
    private static final long WARNING_INTERVAL = Duration.ofMinutes(1).toNanos();

    private final RecordClick recordClick;
    private final ThreadPoolExecutor executor;
    private final AtomicLong lostClicks = new AtomicLong();
    private final AtomicLong nextWarning = new AtomicLong(System.nanoTime());

    ClickListener(RecordClick recordClick) {
        this.recordClick = recordClick;

        var threadFactory = new CustomizableThreadFactory("click-");
        // A recording that hangs must not keep the application from ending.
        threadFactory.setDaemon(true);
        this.executor = new ThreadPoolExecutor(
            THREADS, THREADS, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(QUEUE_CAPACITY), threadFactory);
    }

    @EventListener
    void onAccess(ResourceAccessed access) {
        try {
            executor.execute(() -> record(access));
        } catch (RejectedExecutionException exception) {
            warnLost(1, "the queue is full or closed");
        }
    }

    private void record(ResourceAccessed access) {
        try {
            recordClick.execute(access);
        } catch (RuntimeException exception) {
            // Only the type: the message could repeat data of the visitor.
            warnLost(1, exception.getClass().getName());
        }
    }

    /** At most one warning per interval, with what was lost since the last one. */
    private void warnLost(int clicks, String reason) {
        lostClicks.addAndGet(clicks);
        long now = System.nanoTime();
        long next = nextWarning.get();

        if (now - next >= 0 && nextWarning.compareAndSet(next, now + WARNING_INTERVAL)) {
            LOGGER.warn("{} click(s) not recorded; last reason: {}", lostClicks.getAndSet(0), reason);
        }
    }

    /** Runs before the database connections are closed, since this bean depends on them. */
    @PreDestroy
    void close() {
        executor.shutdown();

        try {
            executor.awaitTermination(SHUTDOWN_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }

        // With the ones that no warning has told yet.
        long lost = lostClicks.addAndGet(executor.shutdownNow().size());
        if (lost > 0) {
            LOGGER.warn("{} click(s) not recorded before the shutdown", lost);
        }
    }
}
