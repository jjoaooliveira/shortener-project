package com.jjoaooliveira.shortener;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
class ActuatorIntegrationTest {
    private static final String HEALTH = "/actuator/health";
    private static final String READINESS = "/actuator/health/readiness";
    private static final AtomicBoolean DEPENDENCY_DOWN = new AtomicBoolean();

    @Autowired
    private MockMvc mockMvc;

    private final String clientIp = UUID.randomUUID().toString();

    /** Stands for the database or Redis, without stopping a container that other tests use. */
    @TestConfiguration
    static class DependencyConfiguration {

        @Bean
        HealthIndicator dependencyHealthIndicator() {
            return () -> (DEPENDENCY_DOWN.get() ? Health.down() : Health.up()).withDetail("secret", "value").build();
        }
    }

    @AfterEach
    void restoreDependency() {
        DEPENDENCY_DOWN.set(false);
    }

    @Test
    void shouldTellOnlyTheStatusToAnyone() throws Exception {
        // Arrange
        String health = "{\"status\":\"UP\",\"groups\":[\"liveness\",\"readiness\"]}";

        // Act and Assert
        perform(get(HEALTH)).andExpect(status().isOk()).andExpect(content().json(health, JsonCompareMode.STRICT));
        perform(get(HEALTH).with(jwt()))
            .andExpect(status().isOk())
            .andExpect(content().json(health, JsonCompareMode.STRICT));
        perform(get(READINESS))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
        perform(head(HEALTH)).andExpect(status().isOk());
        perform(head(READINESS)).andExpect(status().isOk());
    }

    @Test
    void shouldStayReadyWhenADependencyIsDown() throws Exception {
        // Arrange
        DEPENDENCY_DOWN.set(true);

        // Act and Assert
        perform(get(HEALTH))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().json(
                "{\"status\":\"DOWN\",\"groups\":[\"liveness\",\"readiness\"]}", JsonCompareMode.STRICT));
        perform(get(READINESS)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/actuator/", "/actuator/env", "/actuator/info", "/actuator/metrics", "/actuator/heapdump", "/actuator/loggers",
        "/actuator/health/db", "/actuator/health/redis", "/actuator/health/dependency",
        "/actuator/health/readiness/readinessState"
    })
    void shouldNotExposeOtherPaths(String path) throws Exception {
        // Act and Assert
        perform(get(path)).andExpect(status().isUnauthorized());
        perform(get(path).with(jwt())).andExpect(status().isNotFound());
    }

    @Test
    void shouldRequireTokenForOtherHealthPaths() throws Exception {
        // Act and Assert
        for (String path : List.of("/actuator/health/", "/actuator/health/liveness")) {
            perform(get(path)).andExpect(status().isUnauthorized());
            perform(get(path).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
        }
    }

    @Test
    void shouldNotPublishTheIndex() throws Exception {
        // Act and Assert: "/actuator" matches the public "/{code}", but no link has this code.
        perform(get("/actuator")).andExpect(status().isNotFound()).andExpect(content().string(""));
        perform(get("/actuator").with(jwt())).andExpect(status().isNotFound()).andExpect(content().string(""));
    }

    @Test
    void shouldAcceptOnlyReads() throws Exception {
        // Act and Assert
        perform(post(HEALTH)).andExpect(status().isUnauthorized());
        perform(post(HEALTH).with(jwt())).andExpect(status().isMethodNotAllowed());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr(clientIp);
            return servletRequest;
        }));
    }
}
