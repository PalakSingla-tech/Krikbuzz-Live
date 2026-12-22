package com.krikbuzz.event;

import com.krikbuzz.dto.MatchDtos.BallEventDto;

public record BallCommittedEvent(
        String matchId,
        int matchRun,
        int innings,
        int overNumber,
        boolean overCompleted,
        boolean inningsCompleted,
        BallEventDto event
) {}