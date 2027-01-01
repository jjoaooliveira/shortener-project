package com.jjoaooliveira.shortener.infrastructure;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;

import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class ResourcePageRedisSerializer implements RedisSerializer<Page<ResourceDTO>> {
    private final JacksonJsonRedisSerializer<CachedPage> delegate =
            new JacksonJsonRedisSerializer<>(
                    // Right after an update, the cache may still have pages without the newest fields.
                    JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build(),
                    CachedPage.class);

    @Override
    public byte[] serialize(Page<ResourceDTO> page) {
        List<CachedOrder> orders = page.getSort().stream()
                .map(order -> new CachedOrder(
                        order.getProperty(), order.getDirection(), order.isIgnoreCase(), order.getNullHandling()))
                .toList();

        return delegate.serialize(new CachedPage(
                page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), orders));
    }

    @Override
    public Page<ResourceDTO> deserialize(byte[] bytes) {
        CachedPage cached = delegate.deserialize(bytes);

        if (cached == null) {
            return null;
        }

        List<Sort.Order> orders = cached.sort().stream()
                .map(CachedOrder::toOrder)
                .toList();

        return new PageImpl<>(
                cached.content(), PageRequest.of(cached.number(), cached.size(), Sort.by(orders)), cached.total());
    }

    record CachedPage(List<ResourceDTO> content, int number, int size, long total, List<CachedOrder> sort) {
    }

    record CachedOrder(String property, Sort.Direction direction, boolean ignoreCase, Sort.NullHandling nullHandling) {
        Sort.Order toOrder() {
            Sort.Order order = new Sort.Order(direction, property, nullHandling);
            return ignoreCase ? order.ignoreCase() : order;
        }
    }
}
