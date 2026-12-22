package com.krikbuzz.controller;

import com.krikbuzz.dto.ChatDtos.*;
import com.krikbuzz.service.ChatService;
import jakarta.validation.Valid;

import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto post(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PostChatRequest req
    ) {
        UUID userId = UUID.fromString(Objects.requireNonNull(jwt.getSubject()));
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) {
            name = jwt.getClaimAsString("email");
        }
        return chatService.postMessage(id, userId, name, req);
    }

    @GetMapping
    public ChatHistoryResponse history(
            @PathVariable String id,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return chatService.getRecent(id, limit);
    }
}