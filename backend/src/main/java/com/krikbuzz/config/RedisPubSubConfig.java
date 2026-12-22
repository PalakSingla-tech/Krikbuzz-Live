package com.krikbuzz.config;

import com.krikbuzz.websocket.MatchWebSocketHandler;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class RedisPubSubConfig {

    public static final String CHANNEL_PREFIX = "match:";

    @Bean
    RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            MatchWebSocketHandler wsHandler
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(
                (message, pattern) -> {
                    String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
                    if (!channel.startsWith(CHANNEL_PREFIX)) {
                        return;
                    }
                    String matchId = channel.substring(CHANNEL_PREFIX.length());
                    String payload = new String(message.getBody(), StandardCharsets.UTF_8);
                    wsHandler.broadcast(matchId, payload);
                },
                new PatternTopic(CHANNEL_PREFIX + "*")
        );
        return container;
    }
}