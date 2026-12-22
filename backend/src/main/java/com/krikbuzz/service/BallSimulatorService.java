package com.krikbuzz.service;

import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BallSimulatorService {

    private static final String DEMO_MATCH_ID = "demo";
    private static final String LOCK_KEY = "simulator:lock:demo";
    private static final Duration LOCK_TTL = Duration.ofSeconds(10);

    private final MatchService matchService;
    private final StringRedisTemplate redisTemplate;
    private final String instanceId = UUID.randomUUID().toString();

    @Value("${app.simulator.enabled:true}")
    private boolean enabled;

    @Scheduled(fixedRate = 2500)
    public void tick() {
        if (!enabled) {
            return;
        }
        try {
            if (!acquireOrRenewLock()) {
                return;
            }
            matchService.recordNextGeneratedBall(DEMO_MATCH_ID);
        } catch (Exception ex) {
            log.warn("Simulator tick failed (will retry on next tick): {}", ex.getMessage());
        }
    }

    private boolean acquireOrRenewLock() {
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, instanceId, LOCK_TTL);
            if (Boolean.TRUE.equals(acquired)) {
                return true;
            }
            String owner = redisTemplate.opsForValue().get(LOCK_KEY);
            if (instanceId.equals(owner)) {
                redisTemplate.expire(LOCK_KEY, LOCK_TTL);
                return true;
            }
            return false;
        } catch (Exception ex) {
            log.warn("Redis lock unavailable, running simulator locally: {}", ex.getMessage());
            return true;
        }
    }
}