package com.example.elevatorsystem.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * Cache names are shared constants so @Cacheable and @CacheEvict can never
 * drift apart. Backing store is chosen by spring.cache.type: 'simple' keeps
 * everything in memory, 'redis' uses the Redis starter. No code changes
 * between the two.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String ELEVATOR_STATUS = "elevatorStatus";
    public static final String TRAFFIC_OPTIMIZATION = "trafficOptimization";
}
