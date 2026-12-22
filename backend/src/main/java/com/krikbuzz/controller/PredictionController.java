package com.krikbuzz.controller;

import com.krikbuzz.dto.PredictionDtos.*;
import com.krikbuzz.service.PredictionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}")
@RequiredArgsConstructor
public class PredictionController {

    private final PredictionService predictionService;

    @PostMapping("/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    public PredictionDto predict(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreatePredictionRequest req
    ) {
        UUID userId = UUID.fromString(Objects.requireNonNull(jwt.getSubject()));
        return predictionService.placePrediction(id, userId, req);
    }

    @GetMapping("/predictions/me")
    public List<PredictionDto> myPredictions(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(Objects.requireNonNull(jwt.getSubject()));
        return predictionService.getMyPredictions(id, userId);
    }

    @GetMapping("/leaderboard")
    public LeaderboardResponse leaderboard(@PathVariable String id) {
        return predictionService.getLeaderboard(id);
    }
}