package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LoggingSystemProperty;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/** The containers replace the addresses of the database and Redis, but the profile still requires the variables. */
@IntegrationTest
@ActiveProfiles("prod")
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://db.example/shortener",
    "DB_USERNAME=shortener",
    "DB_PASSWORD=secret",
    "SPRING_DATA_REDIS_HOST=redis.example",
    "JWT_ISSUER_URI=https://id.example/realms/shortener",
    "SHORTENER_BASEURL=https://sho.rt"
})
@ExtendWith(OutputCaptureExtension.class)
class ProductionProfileIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    /** Spring Boot keeps the format in a system property, which would reach the contexts of the next tests. */
    @AfterAll
    static void restoreLogFormat() {
        System.clearProperty(LoggingSystemProperty.CONSOLE_STRUCTURED_FORMAT.getEnvironmentVariableName());
    }

    @Test
    void shouldLogInJson(CapturedOutput output) {
        // Act
        LoggerFactory.getLogger(getClass()).warn("structured message");

        // Assert
        String line = output.getOut().lines().filter(text -> text.contains("structured message")).findFirst().orElseThrow();
        assertThat(JsonPath.<String>read(line, "$.message")).isEqualTo("structured message");
        assertThat(JsonPath.<String>read(line, "$.log.level")).isEqualTo("WARN");
        assertThat(JsonPath.<String>read(line, "$.service.name")).isEqualTo("shortener");
    }

    @Test
    void shouldPublishOnlyTheHealth() throws Exception {
        // Act and Assert
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs").with(jwt())).andExpect(status().isNotFound());
    }
}
