package com.jjoaooliveira.shortener.infrastructure;

import java.time.Duration;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;

@Configuration
class CacheConfiguration {
    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .prefixCacheNameWith("shortener:")
                .disableCachingNullValues();

        RedisCacheConfiguration resourcePageConfig = defaults
                .entryTtl(Duration.ofMinutes(1))
                .serializeValuesWith(SerializationPair.fromSerializer(new ResourcePageRedisSerializer()));

        RedisCacheConfiguration customersConfig = defaults
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(CustomerDTO.class)));

        // Writes are asynchronous by default with Lettuce, which lets a read right after an eviction see stale data.
        RedisCacheWriter cacheWriter = RedisCacheWriter.create(connectionFactory, writer -> writer
                .immediateWrites()
                // Clearing uses KEYS by default, which blocks Redis while it walks the whole keyspace.
                .batchStrategy(BatchStrategies.scan(1000)));

        return RedisCacheManager.builder(cacheWriter)
                .cacheDefaults(defaults)
                .withInitialCacheConfigurations(
                        Map.of(
                                "resource:page", resourcePageConfig,
                                "customers", customersConfig
                        ))
                .transactionAware()
                .build();
    }
}
