package com.jjoaooliveira.shortener.resource.usecase;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

/** Decides which hosts a link may point to. */
@Component
public class DestinationPolicy {
    // The rule browsers follow to read a host as an IPv4 address.
    private static final Pattern NUMERIC_LAST_LABEL = Pattern.compile("(^|\\.)([0-9]+|0x[0-9a-f]*)$");
    private static final String OCTET = "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])";
    private static final Pattern IPV4 = Pattern.compile(OCTET + "(\\." + OCTET + "){3}");

    private final String ownHost;
    private final List<String> blockedDomains;

    public DestinationPolicy(ShortLinkProperties shortLinkProperties, DestinationProperties destinationProperties) {
        // Any port: the same host is the same site, and a link to it could lead back to itself.
        this.ownHost = comparable(shortLinkProperties.baseUrl().getHost().toLowerCase(Locale.ROOT)).orElseThrow();
        this.blockedDomains = destinationProperties.blockedDomains().stream()
            .map(domain -> domain.toLowerCase(Locale.ROOT))
            .toList();
    }

    public void requireAllowed(Resource resource) {
        if (!allows(resource)) {
            throw new InvalidValueException("address", "Address points to a blocked domain");
        }
    }

    /** An address that cannot be redirected to is another problem, and is not reported as blocked. */
    public boolean blocks(Resource resource) {
        return resource.hasRedirectableAddress() && !allows(resource);
    }

    /** Only for a resource with a redirectable address, the only kind that has a host. */
    public boolean allows(Resource resource) {
        return comparable(resource.getDestinationHost())
            .filter(host -> !host.equals(ownHost))
            .filter(host -> blockedDomains.stream()
                .noneMatch(domain -> host.equals(domain) || host.endsWith("." + domain)))
            .isPresent();
    }

    /**
     * The host in the only form that is compared. Empty for an IPv4 address in an unusual form, such as 2130706433 or
     * 0x7f.1: browsers read it as 127.0.0.1, and it would go around the rules.
     */
    private static Optional<String> comparable(String host) {
        if (host.startsWith("[")) {
            try {
                // A literal is not looked up in the DNS. An IPv4 address mapped to IPv6 comes back as IPv4.
                return Optional.of(InetAddress.getByName(host).getHostAddress());
            } catch (UnknownHostException exception) {
                return Optional.empty();
            }
        }

        boolean readAsIpv4 = NUMERIC_LAST_LABEL.matcher(host).find();
        return readAsIpv4 && !IPV4.matcher(host).matches() ? Optional.empty() : Optional.of(host);
    }
}
