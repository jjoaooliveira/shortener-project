package com.jjoaooliveira.shortener.click;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.jjoaooliveira.shortener.IntegrationTest;

@IntegrationTest
class StatisticsIntegrationTest {
    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationContext applicationContext;

    private String username;
    private String code;
    private long id;

    @BeforeEach
    void setUp() {
        username = "statistics-" + UUID.randomUUID();
        code = "stats-" + UUID.randomUUID();
        id = insertLink(code, "NULL");
    }

    @Test
    void shouldRecordOnlyWhatTheStatisticsNeed() throws Exception {
        // Act
        perform(get("/{code}", code)
            .header("User-Agent", CHROME)
            .header("Referer", "https://www.google.com/search?q=secret")).andExpect(status().isFound());

        // Assert
        awaitClicks(1);
        Map<String, Object> click = jdbcTemplate.queryForMap("SELECT * FROM clicks WHERE resource_id = ?", id);
        assertThat(click)
            .containsOnlyKeys("id", "resource_id", "clicked_at", "referrer_host", "browser", "device_type", "bot")
            .containsEntry("referrer_host", "google.com")
            .containsEntry("browser", "CHROME")
            .containsEntry("device_type", "DESKTOP")
            .containsEntry("bot", false);
    }

    @Test
    void shouldCountOnlyGetThatRedirects() throws Exception {
        // Arrange
        String expiredCode = "stats-" + UUID.randomUUID();
        long expired = insertLink(expiredCode, "now() - interval '1 day'");

        // Act
        perform(head("/{code}", code).header("User-Agent", CHROME)).andExpect(status().isFound());
        perform(get("/{code}", expiredCode).header("User-Agent", CHROME)).andExpect(status().isGone());
        perform(get("/{code}", "missing-" + UUID.randomUUID())).andExpect(status().isNotFound());
        perform(get("/{code}", code).header("User-Agent", "curl/8.5.0")).andExpect(status().isFound());

        // Assert: a single thread records in order, so the others would already be there.
        awaitClicks(1);
        assertThat(jdbcTemplate.queryForObject("SELECT bot FROM clicks WHERE resource_id = ?", Boolean.class, id))
            .isTrue();
        assertThat(countClicks(expired)).isZero();
    }

    @Test
    void shouldReturnEverySection() throws Exception {
        // Arrange
        insertClick("2026-03-01T10:00:00Z", "google.com", "CHROME", "MOBILE", false);
        insertClick("2026-03-01T11:00:00Z", "google.com", "FIREFOX", "DESKTOP", false);
        insertClick("2026-03-03T10:00:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-03-03T10:00:00Z", null, "OTHER", "OTHER", true);
        insertClick("2026-03-04T00:00:00Z", null, "SAFARI", "MOBILE", false);

        // Act and Assert
        getStatistics("from=2026-03-01&to=2026-03-03")
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/hal+json"))
            .andExpect(content().json("""
                {"from": "2026-03-01", "to": "2026-03-03", "timeZone": "UTC", "includeBots": false,
                 "total": 3, "botClicks": 1,
                 "days": [{"date": "2026-03-01", "clicks": 2}, {"date": "2026-03-02", "clicks": 0},
                          {"date": "2026-03-03", "clicks": 1}],
                 "referrers": [{"host": "google.com", "clicks": 2}, {"clicks": 1}],
                 "browsers": [{"browser": "CHROME", "clicks": 2}, {"browser": "FIREFOX", "clicks": 1}],
                 "devices": [{"deviceType": "MOBILE", "clicks": 2}, {"deviceType": "DESKTOP", "clicks": 1}],
                 "_links": {
                   "self": {"href": "http://localhost/api/resources/%1$d/statistics?from=2026-03-01&to=2026-03-03&timeZone=UTC&includeBots=false"},
                   "resource": {"href": "http://localhost/api/resources/%1$d"}}}
                """.formatted(id), JsonCompareMode.STRICT));

        getStatistics("from=2026-03-01&to=2026-03-03&includeBots=true")
            .andExpect(jsonPath("$.total").value(4))
            .andExpect(jsonPath("$.botClicks").value(1))
            .andExpect(jsonPath("$.days[*].clicks", contains(2, 0, 2)))
            // Equal counts: direct visits first.
            .andExpect(jsonPath("$.referrers[0].host").doesNotExist())
            .andExpect(jsonPath("$.referrers[*].clicks", contains(2, 2)))
            .andExpect(jsonPath("$.browsers[*].browser", contains("CHROME", "FIREFOX", "OTHER")));
    }

    @Test
    void shouldLimitReferrersToTheTenLargest() throws Exception {
        // Arrange
        for (int i = 11; i >= 0; i--) {
            insertClick("2026-03-01T10:00:00Z", "site-%02d.com".formatted(i), "CHROME", "MOBILE", false);
        }
        insertClick("2026-03-01T10:00:00Z", "site-11.com", "CHROME", "MOBILE", false);

        // Act and Assert
        getStatistics("from=2026-03-01&to=2026-03-01")
            .andExpect(jsonPath("$.total").value(13))
            .andExpect(jsonPath("$.referrers[*].host", contains("site-11.com", "site-00.com", "site-01.com",
                "site-02.com", "site-03.com", "site-04.com", "site-05.com", "site-06.com", "site-07.com", "site-08.com")));
    }

    @Test
    void shouldSeparateTheDaysAtMidnightOfTheTimeZone() throws Exception {
        // Arrange: midnight in Sao Paulo is 03:00 UTC.
        insertClick("2026-03-01T02:59:59.999999Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-03-01T03:00:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-03-02T02:59:59.999999Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-03-02T03:00:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-03-03T03:00:00Z", null, "CHROME", "MOBILE", false);

        // Act and Assert
        getStatistics("from=2026-03-01&to=2026-03-02&timeZone=America/Sao_Paulo")
            .andExpect(jsonPath("$.days[*].clicks", contains(2, 1)))
            .andExpect(jsonPath("$.total").value(3));
        getStatistics("from=2026-03-01&to=2026-03-02").andExpect(jsonPath("$.days[*].clicks", contains(2, 2)));
    }

    @Test
    void shouldCountInDaysAffectedByDaylightSavingTime() throws Exception {
        // Arrange: November 1 has 25 hours in New York, and December 30, 2011 did not exist in Samoa.
        insertClick("2026-11-02T04:30:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-11-02T05:00:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2011-12-30T10:00:00Z", null, "CHROME", "MOBILE", false);

        // Act and Assert
        getStatistics("from=2026-11-01&to=2026-11-02&timeZone=America/New_York")
            .andExpect(jsonPath("$.days[*].clicks", contains(1, 1)));
        getStatistics("from=2011-12-29&to=2011-12-31&timeZone=Pacific/Apia")
            .andExpect(jsonPath("$.days[*].clicks", contains(0, 0, 1)));
    }

    @Test
    void shouldNotDependOnTheTimeZoneOfTheServer() throws Exception {
        // Arrange: this midnight is the first of the two 01:00 that New York had on that day.
        TimeZone original = TimeZone.getDefault();
        insertClick("2026-11-01T04:30:00Z", null, "CHROME", "MOBILE", false);
        insertClick("2026-11-01T05:30:00Z", null, "CHROME", "MOBILE", false);

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));

            // Act and Assert
            getStatistics("from=2026-10-31&to=2026-11-01&timeZone=America/Bogota")
                .andExpect(jsonPath("$.days[*].clicks", contains(1, 1)));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void shouldUseTheLastThirtyDaysByDefaultAndCountANewClick() throws Exception {
        // Arrange
        perform(get("/{code}", code).header("User-Agent", CHROME)).andExpect(status().isFound());
        awaitClicks(1);

        // Act
        LocalDate before = LocalDate.now(ZoneId.of("UTC"));
        var result = getStatistics("");

        // Assert
        result.andExpect(jsonPath("$.days", hasSize(30))).andExpect(jsonPath("$.total").value(1));
        String to = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.to");
        assertThat(LocalDate.parse(to)).isBetween(before, before.plusDays(1));
    }

    @Test
    void shouldReproduceThePeriodInTheSelfLink() throws Exception {
        // Arrange: the plus sign would become a space if it were not encoded.
        String body = getStatistics("from=2026-03-01&timeZone=Etc/GMT%2B3&to=2026-03-02&includeBots=true")
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        // Act
        String again = authenticated(get(URI.create(JsonPath.read(body, "$._links.self.href"))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(again).isEqualTo(body).contains("\"timeZone\":\"Etc/GMT+3\"");
    }

    @Test
    void shouldReturn404ForMissingLinkOrOfAnotherUser() throws Exception {
        // Arrange
        long own = id;
        username = "statistics-" + UUID.randomUUID();

        // Act and Assert
        for (long target : List.of(own, Long.MAX_VALUE)) {
            authenticated(get("/api/resources/{id}/statistics", target))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType("application/problem+json"));
        }
    }

    @Test
    void shouldRequireTokenAndAuthority() throws Exception {
        // Act and Assert
        perform(get("/api/resources/{id}/statistics", id)).andExpect(status().isUnauthorized());
        perform(get("/api/resources/{id}/statistics", id).with(jwt()
            .jwt(token -> token.subject(username))
            .authorities(new SimpleGrantedAuthority("resource:read:list")))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({
        "from, from=yesterday",
        "to, to=2026-02-30",
        "from, from=2026-02-02&to=2026-02-01",
        "from, from=2024-01-01&to=2025-01-01",
        "to, to=%2B999999999-12-31",
        "timeZone, timeZone=Mars/Base",
        ", includeBots=maybe"
    })
    void shouldReturn400ForInvalidParameter(String field, String query) throws Exception {
        // Act
        var result = getStatistics(query);

        // Assert
        result.andExpect(status().isBadRequest()).andExpect(content().contentType("application/problem+json"));
        if (field != null) {
            result.andExpect(jsonPath("$.field").value(field));
        }
    }

    @Test
    void shouldDeleteTheClicksWithTheLink() throws Exception {
        // Arrange
        insertClick("2026-03-01T10:00:00Z", null, "CHROME", "MOBILE", false);

        // Act
        perform(delete("/api/resources/{id}", id).with(jwt()
            .jwt(token -> token.subject(username))
            .authorities(new SimpleGrantedAuthority("resource:delete")))).andExpect(status().isNoContent());

        // Assert
        assertThat(countClicks(id)).isZero();
    }

    @Test
    void shouldDeleteTheClicksWithTheCustomer() throws Exception {
        // Arrange
        insertClick("2026-03-01T10:00:00Z", null, "CHROME", "MOBILE", false);

        // Act
        perform(delete("/api/customers/{username}", username).with(jwt()
            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andExpect(status().isNoContent());

        // Assert
        assertThat(countClicks(id)).isZero();
    }

    @Test
    void shouldKeepTheDefaultExecutorOfSpringBoot() {
        // Assert
        assertThat(applicationContext.containsBean("applicationTaskExecutor")).isTrue();
    }

    private ResultActions getStatistics(String query) throws Exception {
        return authenticated(get(URI.create("/api/resources/" + id + "/statistics?" + query)));
    }

    private void awaitClicks(int expected) {
        await().untilAsserted(() -> assertThat(countClicks(id)).isEqualTo(expected));
    }

    private int countClicks(long resourceId) {
        return jdbcTemplate.queryForObject(
            "SELECT count(*) FROM clicks WHERE resource_id = ?", Integer.class, resourceId);
    }

    private long insertLink(String newCode, String expiresAt) {
        return jdbcTemplate.queryForObject(
            "INSERT INTO resources (code, address, created_at, username, expires_at) "
                + "VALUES (?, 'https://example.com', now(), ?, " + expiresAt + ") RETURNING id",
            Long.class, newCode, username);
    }

    private void insertClick(String clickedAt, String referrerHost, String browser, String deviceType, boolean bot) {
        jdbcTemplate.update(
            "INSERT INTO clicks (resource_id, clicked_at, referrer_host, browser, device_type, bot) "
                + "VALUES (?, CAST(? AS timestamptz), ?, ?, ?, ?)",
            id, clickedAt, referrerHost, browser, deviceType, bot);
    }

    private ResultActions authenticated(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request.with(jwt()
            .jwt(token -> token.subject(username))
            .authorities(new SimpleGrantedAuthority("resource:read"))));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr(username);
            return servletRequest;
        }));
    }
}
