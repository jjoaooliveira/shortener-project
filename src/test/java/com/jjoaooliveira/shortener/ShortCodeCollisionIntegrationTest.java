package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.jjoaooliveira.shortener.resource.usecase.ShortCodeGenerator;

/** Goes through HTTP because the request shares one persistence context (open-in-view) between the attempts. */
@IntegrationTest
class ShortCodeCollisionIntegrationTest {
    private static final String NEW_ADDRESS = "https://example.com/new";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private ShortCodeGenerator shortCodeGenerator;

    private String username;
    private String takenCode;
    private String freeCode;

    @BeforeEach
    void setUp() {
        username = "collision-" + UUID.randomUUID();
        takenCode = randomCode();
        freeCode = randomCode();
        jdbcTemplate.update(
            "INSERT INTO resources (code, address, created_at, username) VALUES (?, ?, now(), ?)",
            takenCode, "https://example.com/old", "another-user");
    }

    @Test
    void shouldCreateWithAnotherCodeWhenCodesAreTaken() throws Exception {
        when(shortCodeGenerator.generate()).thenReturn(takenCode, takenCode, freeCode);
        // Caches the empty list, which the creation has to evict.
        list().andExpect(jsonPath("$.page.totalElements").value(0));

        create().andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(freeCode));

        verify(shortCodeGenerator, times(3)).generate();
        assertThat(addressOf(takenCode)).isEqualTo("https://example.com/old");
        assertThat(addressOf(freeCode)).isEqualTo(NEW_ADDRESS);
        list().andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void shouldReturn503WhenEveryAttemptCollides() throws Exception {
        when(shortCodeGenerator.generate()).thenReturn(takenCode);

        create()
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.detail").value("A unique short code could not be generated, try again later"));

        verify(shortCodeGenerator, times(5)).generate();
        assertThat(countOfUser()).isZero();
    }

    @Test
    void shouldNotRetryWhenAnotherDatabaseRuleIsViolated() {
        when(shortCodeGenerator.generate()).thenReturn("x".repeat(51));

        assertThatThrownBy(this::create).hasCauseInstanceOf(DataIntegrityViolationException.class);

        verify(shortCodeGenerator, times(1)).generate();
        assertThat(countOfUser()).isZero();
    }

    @Test
    void shouldReturn409WithoutTryingAnotherCodeWhenAliasIsTaken() throws Exception {
        createWithAlias(takenCode)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.field").value("alias"));

        verifyNoInteractions(shortCodeGenerator);
        assertThat(addressOf(takenCode)).isEqualTo("https://example.com/old");
        assertThat(countOfUser()).isZero();
    }

    @Test
    void shouldNotReuseCodeOfDeletedLink() throws Exception {
        jdbcTemplate.update("DELETE FROM resources WHERE code = ?", takenCode);
        when(shortCodeGenerator.generate()).thenReturn(takenCode, freeCode);

        createWithAlias(takenCode)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.field").value("alias"));
        create().andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(freeCode));

        verify(shortCodeGenerator, times(2)).generate();
    }

    @Test
    void shouldNotReuseCodeWhoseDeletionWasStillRunning() throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<ResultActions> creation = transactionTemplate.execute(transaction -> {
                jdbcTemplate.update("DELETE FROM resources WHERE code = ?", takenCode);
                var started = executor.submit(() -> createWithAlias(takenCode));
                // The insert waits for this transaction to end.
                assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });

            creation.get(10, TimeUnit.SECONDS).andExpect(status().isConflict());
        }
        assertThat(countOfUser()).isZero();
    }

    private ResultActions createWithAlias(String alias) throws Exception {
        return send(post("/api/resources")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"address\":\"" + NEW_ADDRESS + "\",\"alias\":\"" + alias + "\"}"));
    }

    private ResultActions create() throws Exception {
        return send(post("/api/resources")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"address\":\"" + NEW_ADDRESS + "\"}"));
    }

    private ResultActions list() throws Exception {
        return send(get("/api/customers/me/resources")).andExpect(status().isOk());
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request
            .with(jwt()
                .jwt(token -> token.subject(username))
                .authorities(
                    new SimpleGrantedAuthority("resource:create"),
                    new SimpleGrantedAuthority("resource:read:list"))));
    }

    private String addressOf(String code) {
        return jdbcTemplate.queryForObject("SELECT address FROM resources WHERE code = ?", String.class, code);
    }

    private Integer countOfUser() {
        return jdbcTemplate.queryForObject(
            "SELECT count(*) FROM resources WHERE username = ?", Integer.class, username);
    }

    private static String randomCode() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
