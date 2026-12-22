package com.krikbuzz.dto;

import com.krikbuzz.entity.ChatMessage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {
    private ChatDtos() {}

    public record PostChatRequest(
            @NotBlank @Size(max = 500) String text
    ) {
        public PostChatRequest {
            text = text != null ? text.trim() : null;
        }
    }

    public record ChatMessageDto(
            Long id,
            String matchId,
            UUID userId,
            String userName,
            String text,
            Instant createdAt
    ) {
        public static ChatMessageDto from(ChatMessage m) {
            return new ChatMessageDto(
                    m.getId(), m.getMatchId(), m.getUserId(),
                    m.getUserName(), m.getText(), m.getCreatedAt()
            );
        }
    }

    public record ChatEventDto(String type, String matchId, ChatMessageDto message) {
        public static ChatEventDto of(ChatMessageDto dto) {
            return new ChatEventDto("chat", dto.matchId(), dto);
        }
    }

    public record ChatHistoryResponse(String matchId, List<ChatMessageDto> messages) {}
}