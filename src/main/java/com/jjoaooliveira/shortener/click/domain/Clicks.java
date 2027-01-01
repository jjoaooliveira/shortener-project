package com.jjoaooliveira.shortener.click.domain;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The periods include the start and exclude the end. */
public interface Clicks extends JpaRepository<Click, Long> {

    /**
     * Counts, with the bots apart, between each limit and the next. The limits are in order, and the first interval is 1.
     * Intervals without clicks are absent.
     */
    @Query(nativeQuery = true, value = """
        SELECT width_bucket(clicked_at, CAST(:limits AS timestamptz[])) AS "interval", bot AS "bot", count(*) AS "clicks"
        FROM clicks
        WHERE resource_id = :resourceId AND clicked_at >= :start AND clicked_at < :end
        GROUP BY 1, 2
        """)
    List<IntervalCount> countByInterval(
        @Param("resourceId") Long resourceId,
        @Param("start") Instant start,
        @Param("end") Instant end,
        @Param("limits") Instant[] limits);

    /** The 10 hosts with most clicks. */
    @Query(nativeQuery = true, value = """
        SELECT referrer_host AS "name", count(*) AS "clicks"
        FROM clicks
        WHERE resource_id = :resourceId AND clicked_at >= :start AND clicked_at < :end AND (:includeBots OR NOT bot)
        GROUP BY referrer_host
        ORDER BY count(*) DESC, referrer_host NULLS FIRST
        LIMIT 10
        """)
    List<NameCount> countByReferrerHost(
        @Param("resourceId") Long resourceId,
        @Param("start") Instant start,
        @Param("end") Instant end,
        @Param("includeBots") boolean includeBots);

    @Query(nativeQuery = true, value = """
        SELECT browser AS "name", count(*) AS "clicks"
        FROM clicks
        WHERE resource_id = :resourceId AND clicked_at >= :start AND clicked_at < :end AND (:includeBots OR NOT bot)
        GROUP BY browser
        ORDER BY count(*) DESC, browser
        """)
    List<NameCount> countByBrowser(
        @Param("resourceId") Long resourceId,
        @Param("start") Instant start,
        @Param("end") Instant end,
        @Param("includeBots") boolean includeBots);

    @Query(nativeQuery = true, value = """
        SELECT device_type AS "name", count(*) AS "clicks"
        FROM clicks
        WHERE resource_id = :resourceId AND clicked_at >= :start AND clicked_at < :end AND (:includeBots OR NOT bot)
        GROUP BY device_type
        ORDER BY count(*) DESC, device_type
        """)
    List<NameCount> countByDeviceType(
        @Param("resourceId") Long resourceId,
        @Param("start") Instant start,
        @Param("end") Instant end,
        @Param("includeBots") boolean includeBots);

    interface IntervalCount {
        int getInterval();
        boolean getBot();
        long getClicks();
    }

    interface NameCount {
        String getName();
        long getClicks();
    }
}
