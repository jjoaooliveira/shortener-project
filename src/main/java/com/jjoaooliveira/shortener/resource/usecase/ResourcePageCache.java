package com.jjoaooliveira.shortener.resource.usecase;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Keys and per-user eviction of the {@code resource:page} cache. */
@Component
public class ResourcePageCache {
    public static final String NAME = "resource:page";

    private static final String VERSION_KEY_PREFIX = "shortener:resource:page-version:";
    private static final String INITIAL_VERSION = "0";
    // Far longer than a page lives in the cache, so going back to the initial version never finds an old page.
    private static final Duration VERSION_TTL = Duration.ofMinutes(10);

    private final CacheManager cacheManager;
    private final StringRedisTemplate redisTemplate;

    public ResourcePageCache(CacheManager cacheManager, StringRedisTemplate redisTemplate) {
        this.cacheManager = cacheManager;
        this.redisTemplate = redisTemplate;
    }

    /**
     * The version is read before the query of the page. A page read before a write and stored after the eviction
     * therefore keeps the old version, and nobody finds it.
     */
    public String key(String username, String search, Pageable pageable) {
        return userPrefix(username)
                + version(username) + ":"
                + encode(search) + ":"
                + pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + pageable.getSort();
    }

    /** Removes every cached page of one user, after the current transaction commits, if there is one. */
    public void evict(String username) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evictNow(username);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evictNow(username);
            }
        });
    }

    private void evictNow(String username) {
        redisTemplate.opsForValue().set(versionKey(username), UUID.randomUUID().toString(), VERSION_TTL);
        // Nobody reads the pages of the old version anymore; this only frees their memory.
        clear(userPrefix(username) + "*");
    }

    private String version(String username) {
        String version = redisTemplate.opsForValue().get(versionKey(username));
        return version == null ? INITIAL_VERSION : version;
    }

    private static String versionKey(String username) {
        return VERSION_KEY_PREFIX + encode(username);
    }

    private void clear(String pattern) {
        // The transaction-aware decorator does not expose clearing by pattern, so the Redis cache is unwrapped.
        TransactionAwareCacheDecorator cache = (TransactionAwareCacheDecorator) cacheManager.getCache(NAME);
        ((RedisCache) cache.getTargetCache()).clear(pattern);
    }

    // Encoded so that a username can contain neither the separator nor Redis pattern characters such as '*'.
    private static String userPrefix(String username) {
        return encode(username) + ":";
    }

    private static String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(UTF_8));
    }
}
