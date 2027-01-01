package com.jjoaooliveira.shortener.infrastructure;

import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Stops the startup in production with an unsafe setting. An empty variable would pass unnoticed: the base URL,
 * for example, would go back to localhost.
 * It is a post-processor to run before any other bean, so before the migrations.
 */
@Component
@Profile("prod")
class RequiredProductionSettings implements BeanFactoryPostProcessor, EnvironmentAware {
    private static final Map<String, String> VARIABLES = Map.of(
        "spring.datasource.url", "DB_URL",
        "spring.datasource.username", "DB_USERNAME",
        "spring.datasource.password", "DB_PASSWORD",
        "spring.data.redis.host", "SPRING_DATA_REDIS_HOST",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri", "JWT_ISSUER_URI",
        "shortener.base-url", "SHORTENER_BASEURL");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        // Reading a property whose variable is missing already fails, with the name of the variable.
        VARIABLES.forEach((property, variable) -> require(
            !environment.getProperty(property, "").isBlank(), variable + " is empty. The prod profile requires it."));

        requireHttps("shortener.base-url");
        // Over http, someone between the API and the issuer could replace the keys and sign their own tokens.
        requireHttps("spring.security.oauth2.resourceserver.jwt.issuer-uri");
        // Another active profile, such as dev, or a variable could turn it on.
        require(!environment.getProperty("springdoc.api-docs.enabled", Boolean.class, false),
            "The OpenAPI contract cannot be published in the prod profile.");
    }

    private void requireHttps(String property) {
        require(environment.getProperty(property, "").toLowerCase(Locale.ROOT).startsWith("https://"),
            VARIABLES.get(property) + " must use https in the prod profile.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
