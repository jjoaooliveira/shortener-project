package com.jjoaooliveira.shortener.click.domain;

import java.util.Locale;
import java.util.stream.Stream;

/**
 * What the User-Agent header tells about the visitor. The visitor controls the text, so it is only searched for fixed
 * parts, without regular expressions.
 */
record UserAgent(Browser browser, DeviceType deviceType, boolean bot) {
    private static final String[] BOTS = {
        // Crawlers. By convention they also give an address that explains them, as in "(+http://...)".
        "bot", "crawl", "spider", "slurp", "+http", "mediapartners-google", "googleother", "google-inspectiontool",
        "feedfetcher", "facebookcatalog", "meta-externalagent", "chatgpt-user", "perplexity-user", "lighthouse", "pingdom",
        // Link previews of messengers and social networks.
        "facebookexternalhit", "whatsapp", "preview", "embedly", "iframely", "vkshare",
        // HTTP clients.
        "curl/", "wget", "python", "aiohttp", "scrapy", "java/", "okhttp", "httpclient", "http-client", "http_client",
        "dalvik/", "node-fetch", "axios/", "undici", "libwww-perl", "ruby", "php/", "guzzle", "httpie", "postmanruntime",
        "insomnia", "powershell", "dart:io",
        // Automated browsers.
        "headless", "phantomjs"
    };

    static UserAgent parse(String header) {
        if (header == null || header.isBlank()) {
            return new UserAgent(Browser.OTHER, DeviceType.OTHER, true);
        }

        String text = header.toLowerCase(Locale.ROOT);
        return new UserAgent(browserOf(text), deviceTypeOf(text), isBot(text));
    }

    private static boolean isBot(String text) {
        // Cubot is a phone brand, whose name appears in the browsers of its devices.
        return containsAny(text.replace("cubot", ""), BOTS);
    }

    // From the most specific to the most generic: most browsers also claim to be Chrome and Safari.
    private static Browser browserOf(String text) {
        if (containsAny(text, "edg/", "edge/", "edga/", "edgios/")) {
            return Browser.EDGE;
        }
        if (containsAny(text, "opr/", "opera", "opios/", "opt/")) {
            return Browser.OPERA;
        }
        if (text.contains("samsungbrowser/")) {
            return Browser.SAMSUNG_INTERNET;
        }
        if (containsAny(text, "yabrowser/", "vivaldi/", "ucbrowser/", "miuibrowser/", "huaweibrowser/")) {
            return Browser.OTHER;
        }
        if (containsAny(text, "firefox/", "fxios/")) {
            return Browser.FIREFOX;
        }
        if (containsAny(text, "chrome/", "chromium/", "crios/")) {
            return Browser.CHROME;
        }
        // The old Android browser also has both parts.
        if (text.contains("safari/") && text.contains("version/") && !text.contains("android")) {
            return Browser.SAFARI;
        }
        return Browser.OTHER;
    }

    private static DeviceType deviceTypeOf(String text) {
        if (containsAny(text, "smart-tv", "smarttv", "android tv", "googletv", "crkey")) {
            return DeviceType.OTHER;
        }
        // Before Android, which Windows Phone claims to be.
        if (containsAny(text, "windows phone", "iphone", "ipod", "opera mini", "opera mobi")) {
            return DeviceType.MOBILE;
        }
        // Before "tablet", since old versions of Internet Explorer say "Tablet PC".
        if (text.contains("windows nt")) {
            return DeviceType.DESKTOP;
        }
        if (containsAny(text, "ipad", "tablet")) {
            return DeviceType.TABLET;
        }
        if (text.contains("mobile")) {
            return DeviceType.MOBILE;
        }
        if (text.contains("android")) {
            return DeviceType.TABLET;
        }
        return containsAny(text, "macintosh", "x11", "linux") ? DeviceType.DESKTOP : DeviceType.OTHER;
    }

    private static boolean containsAny(String text, String... parts) {
        return Stream.of(parts).anyMatch(text::contains);
    }
}
