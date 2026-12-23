package com.krikbuzz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class AiDtos {
    private AiDtos() {}

    public record AskRequest(@NotBlank @Size(max = 300) String question) {
        public AskRequest {
            question = question != null ? question.trim() : null;
        }
    }

    public record AskResponse(String answer) {}

    public record CommentaryEventDto(String type, String matchId, long seq, String text) {
        public static CommentaryEventDto of(String matchId, long seq, String text) {
            return new CommentaryEventDto("commentary", matchId, seq, text);
        }
    }

    public record SummaryDto(
            String matchId,
            int matchRun,
            int innings,
            List<String> highlights,
            Instant createdAt
    ) {}

    public record SummaryEventDto(
            String type,
            String matchId,
            int matchRun,
            int innings,
            List<String> highlights
    ) {}
}