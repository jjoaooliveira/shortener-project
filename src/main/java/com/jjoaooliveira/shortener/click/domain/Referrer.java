package com.jjoaooliveira.shortener.click.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Site the visitor came from, reduced to the host, since the rest of the URL may hold personal data. */
record Referrer(String host) {
    static final int MAX_LENGTH = 253;
    private static final Referrer NONE = new Referrer(null);

    /** The host is null when the header is absent or invalid, or comes from the shortener itself. */
    static Referrer parse(String header, String ownHost) {
        String host = header == null ? null : hostOf(header.strip());

        return host == null || host.length() > MAX_LENGTH || host.equals(normalize(ownHost))
            ? NONE
            : new Referrer(host);
    }

    private static String hostOf(String url) {
        int start = url.indexOf("://") + 3;
        String scheme = url.substring(0, Math.max(0, start - 3));

        if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            return null;
        }

        int end = start;
        while (end < url.length() && "/?#".indexOf(url.charAt(end)) < 0) {
            end++;
        }

        try {
            // Only this part: browsers accept characters that URI refuses in the rest, which may also have been cut.
            String host = new URI("http://" + url.substring(start, end)).getHost();
            return host == null ? null : normalize(host);
        } catch (URISyntaxException exception) {
            return null;
        }
    }

    private static String normalize(String host) {
        String lowered = host.toLowerCase(Locale.ROOT);
        String withoutDot = lowered.endsWith(".") ? lowered.substring(0, lowered.length() - 1) : lowered;
        return withoutDot.startsWith("www.") ? withoutDot.substring(4) : withoutDot;
    }
}
