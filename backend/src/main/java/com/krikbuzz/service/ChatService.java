package com.krikbuzz.service;

import com.krikbuzz.dto.ChatDtos.*;
import com.krikbuzz.entity.ChatMessage;
import com.krikbuzz.repository.ChatMessageRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.websocket.MatchEventPublisher;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ChatService {

    private final MatchRepository matchRepo;
    private final ChatMessageRepository chatRepo;
    private final ChatRateLimiter rateLimiter;
    private final ModerationService moderationService;
    private final MatchEventPublisher eventPublisher;

    public ChatMessageDto postMessage(String matchId, UUID userId, String userName, PostChatRequest req) {
        if (!matchRepo.existsById(matchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        }
        if (!rateLimiter.allow(userId)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Rate limit exceeded: max 5 messages per 10 seconds");
        }
        if (!moderationService.isAllowed(req.text())) {
            throw new ResponseStatusException(HttpStatusCode.valueOf(422),
                    "Message blocked by moderation");
        }

        ChatMessage saved = saveMessage(matchId, userId, userName, req.text());
        ChatMessageDto dto = ChatMessageDto.from(saved);
        eventPublisher.publish(matchId, ChatEventDto.of(dto));
        return dto;
    }

    @Transactional
    protected ChatMessage saveMessage(String matchId, UUID userId, String userName, String text) {
        ChatMessage msg = new ChatMessage();
        msg.setMatchId(matchId);
        msg.setUserId(userId);
        msg.setUserName(userName);
        msg.setText(text);
        return chatRepo.save(msg);
    }

    @Transactional(readOnly = true)
    public ChatHistoryResponse getRecent(String matchId, int limit) {
        if (!matchRepo.existsById(matchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        }
        int safeLimit = Math.max(1, Math.min(limit, 100));
        List<ChatMessageDto> recent = new ArrayList<>(
                chatRepo.findByMatchIdOrderByCreatedAtDescIdDesc(matchId, PageRequest.of(0, safeLimit))
                        .stream()
                        .map(ChatMessageDto::from)
                        .toList()
        );
        Collections.reverse(recent);
        return new ChatHistoryResponse(matchId, recent);
    }
}