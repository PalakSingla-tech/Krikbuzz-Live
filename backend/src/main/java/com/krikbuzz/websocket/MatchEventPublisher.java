package com.krikbuzz.websocket;

import com.krikbuzz.config.RedisPubSubConfig;
import com.krikbuzz.event.BallCommittedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchEventPublisher {

    private final StringRedisTemplate redisTemplate;
    private final MatchWebSocketHandler wsHandler;
    private final ObjectMapper objectMapper;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBallCommitted(BallCommittedEvent event) {
        publish(event.matchId(), event.event());
    }

    public void publish(String matchId, Object payload) {
        String json = objectMapper.writeValueAsString(payload);
        try {
            redisTemplate.convertAndSend(RedisPubSubConfig.CHANNEL_PREFIX + matchId, json);
        } catch (Exception ex) {
            log.warn("Redis publish failed for match {}, falling back to local WS broadcast: {}",
                    matchId, ex.getMessage());
            wsHandler.broadcast(matchId, json);
        }
    }
}