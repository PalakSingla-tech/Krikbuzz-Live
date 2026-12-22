package com.krikbuzz.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatRateLimiter {

    private static final int MAX_MESSAGES = 5;
    private static final long WINDOW_MS = 10_000L;

    private static final DefaultRedisScript<Long> SLIDING_WINDOW_SCRIPT = createScript();

    private final StringRedisTemplate redisTemplate;
    private final Map<UUID, Deque<Long>> localWindows = new ConcurrentHashMap<>();

    public boolean allow(UUID userId) {
        long now = System.currentTimeMillis();
        String key = "chat:rate:" + userId;
        String member = now + ":" + UUID.randomUUID();
        try {
            Long allowed = redisTemplate.execute(
                    SLIDING_WINDOW_SCRIPT,
                    List.of(key),
                    String.valueOf(now),
                    String.valueOf(now - WINDOW_MS),
                    String.valueOf(MAX_MESSAGES),
                    member,
                    String.valueOf(WINDOW_MS / 1000)
            );
            return Long.valueOf(1L).equals(allowed);
        } catch (Exception ex) {
            log.warn("Redis rate limiter unavailable, using in-memory fallback: {}", ex.getMessage());
            return allowLocally(userId, now);
        }
    }

    private boolean allowLocally(UUID userId, long now) {
        Deque<Long> timestamps = localWindows.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = now - WINDOW_MS;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_MESSAGES) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private static DefaultRedisScript<Long> createScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
                redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', tonumber(ARGV[2]))
                local count = redis.call('ZCARD', KEYS[1])
                if count >= tonumber(ARGV[3]) then
                    return 0
                end
                redis.call('ZADD', KEYS[1], tonumber(ARGV[1]), ARGV[4])
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[5]))
                return 1
                """);
        return script;
    }
}