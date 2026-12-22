package com.krikbuzz.websocket;

import com.krikbuzz.dto.MatchDtos.BallEventDto;
import com.krikbuzz.service.MatchService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchWebSocketHandler extends TextWebSocketHandler {

    private final MatchService matchService;
    private final ObjectMapper objectMapper;

    private final Map<String, Set<SessionState>> rooms = new ConcurrentHashMap<>();
    private final Map<String, SessionState> bySessionId = new ConcurrentHashMap<>();

    static final class SessionState {
        final String matchId;
        final WebSocketSession session;
        volatile boolean replaying = true;
        long lastSeq;
        final Queue<String> buffer = new ConcurrentLinkedQueue<>();

        SessionState(String matchId, WebSocketSession raw, long since) {
            this.matchId = matchId;
            // 5s send timeout, 512KB buffer so large since=0 replays don't drop clients
            this.session = new ConcurrentWebSocketSessionDecorator(raw, 5000, 512 * 1024);
            this.lastSeq = since;
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        if (raw.getUri() == null) {
            raw.close(CloseStatus.BAD_DATA);
            return;
        }
        MultiValueMap<String, String> params = UriComponentsBuilder.fromUri(raw.getUri()).build().getQueryParams();
        String matchId = params.getFirst("matchId");
        if (matchId == null || matchId.isBlank()) {
            raw.close(CloseStatus.BAD_DATA);
            return;
        }
        long since = parseSince(params.getFirst("since"));

        SessionState state = new SessionState(matchId.trim(), raw, since);
        // 1. Add to room BEFORE querying DB so concurrent live messages are buffered
        bySessionId.put(raw.getId(), state);
        rooms.computeIfAbsent(state.matchId, k -> ConcurrentHashMap.newKeySet()).add(state);

        try {
            // 2. Replay all missed balls strictly after since
            List<BallEventDto> missed = matchService.getBallsSince(state.matchId, since).balls();
            for (BallEventDto event : missed) {
                state.session.sendMessage(new TextMessage(objectMapper.writeValueAsString(event)));
                state.lastSeq = event.seq();
            }

            // 3. Flush buffered messages in order; deduplicate only type="ball" by seq
            synchronized (state) {
                String buffered;
                while ((buffered = state.buffer.poll()) != null) {
                    JsonNode node = objectMapper.readTree(buffered);
                    String type = node.path("type").asString("");
                    if ("ball".equals(type)) {
                        long seq = node.path("seq").asLong(0);
                        if (seq <= state.lastSeq) {
                            continue;
                        }
                        state.lastSeq = seq;
                    }
                    state.session.sendMessage(new TextMessage(buffered));
                }
                state.replaying = false;
            }
        } catch (Exception ex) {
            log.warn("WebSocket replay failed for session {}: {}", raw.getId(), ex.getMessage());
            removeSession(raw.getId());
            if (raw.isOpen()) {
                raw.close(CloseStatus.SERVER_ERROR);
            }
        }
    }

    public void broadcast(String matchId, String json) {
        Set<SessionState> sessions = rooms.get(matchId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        TextMessage message = new TextMessage(json);
        for (SessionState state : sessions) {
            if (!state.session.isOpen()) {
                removeSession(state.session.getId());
                continue;
            }
            boolean shouldSendNow;
            synchronized (state) {
                if (state.replaying) {
                    state.buffer.add(json);
                    shouldSendNow = false;
                } else {
                    shouldSendNow = true;
                }
            }
            if (!shouldSendNow) {
                continue;
            }
            try {
                state.session.sendMessage(message);
                updateLastSeqIfBall(state, json);
            } catch (Exception ex) {
                log.debug("Dropping dead WebSocket session {}: {}", state.session.getId(), ex.getMessage());
                removeSession(state.session.getId());
            }
        }
    }

    @Scheduled(fixedRate = 25000)
    public void sendHeartbeats() {
        PingMessage ping = new PingMessage();
        for (SessionState state : bySessionId.values()) {
            if (!state.session.isOpen()) {
                removeSession(state.session.getId());
                continue;
            }
            try {
                state.session.sendMessage(ping);
            } catch (IOException ex) {
                removeSession(state.session.getId());
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        removeSession(session.getId());
    }

    private void removeSession(String sessionId) {
        SessionState removed = bySessionId.remove(sessionId);
        if (removed == null) {
            return;
        }
        Set<SessionState> set = rooms.get(removed.matchId);
        if (set != null) {
            set.remove(removed);
            if (set.isEmpty()) {
                rooms.remove(removed.matchId, set);
            }
        }
    }

    private void updateLastSeqIfBall(SessionState state, String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            if ("ball".equals(node.path("type").asString(""))) {
                long seq = node.path("seq").asLong(0);
                synchronized (state) {
                    if (seq > state.lastSeq) {
                        state.lastSeq = seq;
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private long parseSince(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            return Math.max(0, Long.parseLong(raw.trim()));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}