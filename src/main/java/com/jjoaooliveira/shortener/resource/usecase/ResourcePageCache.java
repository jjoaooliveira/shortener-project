package com.jjoaooliveira.shortener.resource.usecase;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Base64;

import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Keys and per-user eviction of the {@code resource:page} cache. */
@Component
public class ResourcePageCache {
    public static final String NAME = "resource:page";

    private final CacheManager cacheManager;

    public ResourcePageCache(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public String key(String username, String search, Pageable pageable) {
        return userPrefix(username)
                + encode(search) + ":"
                + pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + pageable.getSort();
    }

    /** Removes every cached page of one user, after the current transaction commits, if there is one. */
    public void evict(String username) {
        final String pattern = userPrefix(username) + "*";

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            clear(pattern);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                clear(pattern);
            }
        });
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
