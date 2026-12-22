package com.krikbuzz.dto;

import com.krikbuzz.entity.Prediction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PredictionDtos {
    private PredictionDtos() {}

    public record CreatePredictionRequest(
            @NotNull Integer innings,
            @NotNull Integer over,
            @NotBlank String bucket
    ) {}

    public record PredictionDto(
            Long id,
            String matchId,
            int matchRun,
            int innings,
            int over,
            String bucket,
            Integer pointsAwarded,
            boolean scored,
            Instant createdAt
    ) {
        public static PredictionDto from(Prediction p) {
            return new PredictionDto(
                    p.getId(), p.getMatchId(), p.getMatchRun(), p.getInnings(),
                    p.getOverNumber(), p.getBucket(), p.getPointsAwarded(),
                    p.isScored(), p.getCreatedAt()
            );
        }
    }

    public record LeaderboardEntryDto(
            int rank,
            UUID userId,
            String name,
            long points,
            long exactHits,
            long predictionsCount
    ) {}

    public record LeaderboardResponse(String matchId, List<LeaderboardEntryDto> leaderboard) {}
}