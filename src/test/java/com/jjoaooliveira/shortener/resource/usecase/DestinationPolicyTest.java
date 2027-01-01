package com.jjoaooliveira.shortener.resource.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

class DestinationPolicyTest {
    private final DestinationPolicy policy = new DestinationPolicy(
        new ShortLinkProperties(URI.create("https://Sho.rt:8443")),
        new DestinationProperties(List.of("Blocked.com", "co.evil")));

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(DestinationConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(DestinationProperties.class)
    static class DestinationConfiguration {
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://sho.rt", "http://SHO.RT/Ab12Cd34", "https://sho.rt./x", "http://sho.rt:9999", "https://user@sho.rt/x",
        "https://blocked.com/a", "https://BLOCKED.com.", "https://www.blocked.com", "https://a.b.co.evil:8080/x",
        "https://example.com@blocked.com/"
    })
    void shouldRefuseOwnHostAndBlockedDomains(String address) {
        InvalidValueException exception =
            assertThrows(InvalidValueException.class, () -> policy.requireAllowed(resource(address)));

        assertThat(exception.getField()).contains("address");
        assertThat(policy.allows(resource(address))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://example.com", "https://notblocked.com", "https://blocked.com.br", "https://evil", "https://mysho.rt",
        "https://example.com/blocked.com", "https://blocked.com@example.com/", "http://[::1]/", "http://10.0.0.1:81/x",
        "https://1password.com", "https://example.co1"
    })
    void shouldAllowOtherHosts(String address) {
        assertThat(policy.allows(resource(address))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://203.0.113.10/", "http://3405803786/", "http://0xcb00710a/", "http://0313.0.0161.012/",
        "http://203.0.28938/", "http://203.0.113.0xa/", "http://203.0.113.10./", "http://[::ffff:203.0.113.10]/",
        "http://[::ffff:cb00:710a]/"
    })
    void shouldRefuseEveryFormOfTheOwnIpAddress(String address) {
        DestinationPolicy ipPolicy = new DestinationPolicy(
            new ShortLinkProperties(URI.create("http://203.0.113.10")), new DestinationProperties(List.of()));

        // Some forms are not even accepted as an address.
        InvalidValueException exception =
            assertThrows(InvalidValueException.class, () -> ipPolicy.requireAllowed(resource(address)));

        assertThat(exception.getField()).contains("address");
        assertThat(ipPolicy.allows(resource("http://203.0.113.11/"))).isTrue();
    }

    @Test
    void shouldBlockNoDomainByDefault() {
        contextRunner.run(context -> assertThat(context.getBean(DestinationProperties.class).blockedDomains()).isEmpty());
    }

    @Test
    void shouldReadDomainsSeparatedByComma() {
        contextRunner
            .withPropertyValues("shortener.destination.blocked-domains=bit.ly, xn--exmplo-qta.com")
            .run(context -> assertThat(context.getBean(DestinationProperties.class).blockedDomains())
                .containsExactly("bit.ly", "xn--exmplo-qta.com"));
    }

    @Test
    void shouldTreatBlankAsNoDomain() {
        contextRunner
            .withPropertyValues("shortener.destination.blocked-domains=")
            .run(context -> assertThat(context.getBean(DestinationProperties.class).blockedDomains()).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://bit.ly", "*.bit.ly", ".bit.ly", "bit.ly/", "bit.ly:443", "exemplô.com", "bit..ly"
    })
    void shouldNotStartWithValueThatWouldNeverMatch(String domain) {
        contextRunner
            .withPropertyValues("shortener.destination.blocked-domains=" + domain)
            .run(context -> assertThat(context).hasFailed());
    }

    private static Resource resource(String address) {
        return ResourceFactory.makeResource("Ab12Cd34", address, Instant.now(), "customer-123");
    }
}
