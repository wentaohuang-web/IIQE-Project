package com.ruoyi.framework.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置
 * design.md §7: 迁移 ConcurrentHashMap 内存缓存到 Redis
 *
 * Key 规范:
 *   scope:{userId}:{subjectId}       → Redis Set<Long>    — 精选千题 Scope
 *   idempotent:{clientSubmitId}       → Redis String ""    — 答题提交幂等 (TTL 5min)
 *   daily_limit:{userId}:{date}      → Redis String (INCR) — 每日限额计数 (TTL 26h)
 *   bloom:{userId}:{subjectId}       → Guava BloomFilter (仍保持内存, V2 迁移 RedisBloom)
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }
}
