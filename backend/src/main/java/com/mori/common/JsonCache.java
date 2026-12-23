package com.mori.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Small read-through cache on Redis that stores JSON strings. PostgreSQL stays the source of truth:
 * every failure (Redis down, bad JSON) falls back to the loader, so caching can never break a request.
 */
@Component
public class JsonCache {

    /** Key prefixes of public content (menu, products, outlets) that admin edits must clear. */
    public static final String MENU = "menu:";
    public static final String PRODUCT = "product:";
    public static final String FEATURED = "featured:";
    public static final String OUTLETS = "outlets:";

    private static final Logger log = LoggerFactory.getLogger(JsonCache.class);
    private static final String ROOT = "cache:";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public JsonCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** A cache that always calls the loader. Used by unit tests and anywhere Redis is not wanted. */
    public static JsonCache passthrough() {
        return new JsonCache(null, null);
    }

    public <T> T get(String key, Duration ttl, TypeReference<T> type, Supplier<T> loader) {
        if (redis == null || mapper == null) {
            return loader.get();
        }
        String redisKey = ROOT + key;
        try {
            String cached = redis.opsForValue().get(redisKey);
            if (cached != null) {
                return mapper.readValue(cached, type);
            }
        } catch (Exception e) {
            log.warn("Cache read failed for {}: {}", redisKey, e.getMessage());
        }
        T value = loader.get();
        if (value != null) {
            try {
                redis.opsForValue().set(redisKey, mapper.writeValueAsString(value), ttl);
            } catch (Exception e) {
                log.warn("Cache write failed for {}: {}", redisKey, e.getMessage());
            }
        }
        return value;
    }

    /** Deletes every cached entry whose key starts with the prefix. */
    public void evictPrefix(String prefix) {
        if (redis == null) {
            return;
        }
        try {
            Set<String> keys = new HashSet<>();
            ScanOptions options = ScanOptions.scanOptions().match(ROOT + prefix + "*").count(200).build();
            try (Cursor<String> cursor = redis.scan(options)) {
                while (cursor.hasNext()) {
                    keys.add(cursor.next());
                }
            }
            if (!keys.isEmpty()) {
                redis.delete(keys);
            }
        } catch (RuntimeException e) {
            log.warn("Cache eviction failed for {}: {}", prefix, e.getMessage());
        }
    }

    /** Clears all cached public content. Call after an admin edit has been committed. */
    public void evictContent() {
        evictPrefix(MENU);
        evictPrefix(PRODUCT);
        evictPrefix(FEATURED);
        evictPrefix(OUTLETS);
    }
}
