package com.krikbuzz.service;

import com.krikbuzz.dto.PredictionDtos.*;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;
import com.krikbuzz.entity.Prediction;
import com.krikbuzz.mapper.PredictionMapper;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.repository.PredictionRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PredictionService {

    private static final Set<String> VALID_BUCKETS = Set.of("0-5", "6-10", "11+");

    private final MatchRepository matchRepo;
    private final MatchStateRepository stateRepo;
    private final BallRepository ballRepo;
    private final PredictionRepository predictionRepo;
    private final PredictionMapper predictionMapper;

    @Transactional
    public PredictionDto placePrediction(String matchId, UUID userId, CreatePredictionRequest req) {
        String bucket = req.bucket().trim();
        if (!VALID_BUCKETS.contains(bucket)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bucket must be 0-5, 6-10, or 11+");
        }

        Match match = matchRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
        MatchState state = stateRepo.findForUpdate(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state not found"));

        if (req.innings() != state.getInnings()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Predictions are only open for the current innings");
        }

        int lb = state.getLegalBalls();
        int nextOver = (lb % 6 == 0) ? (lb / 6) : (lb / 6 + 1);
        if (nextOver >= match.getTotalOvers()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No overs remaining to predict");
        }
        if (req.over() != nextOver) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Predictions are locked; only over " + nextOver + " can be predicted right now");
        }

        // Lock even if only a WIDE/NO_BALL has been bowled in that over
        boolean overAlreadyStarted = ballRepo.existsByMatchIdAndMatchRunAndInningsAndOverNumber(
                matchId, state.getMatchRun(), state.getInnings(), nextOver);
        if (overAlreadyStarted) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Over " + nextOver + " has already started");
        }

        if (predictionRepo.existsByMatchIdAndMatchRunAndUserIdAndInningsAndOverNumber(
                matchId, state.getMatchRun(), userId, state.getInnings(), nextOver)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already predicted for this over");
        }

        Prediction prediction = predictionMapper.toEntity(matchId, state.getMatchRun(), userId,
                                state.getInnings(), nextOver, bucket);

        try {
            prediction = predictionRepo.saveAndFlush(prediction);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already predicted for this over");
        }
        return PredictionDto.from(prediction);
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse getLeaderboard(String matchId) {
        if (!matchRepo.existsById(matchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        }
        List<PredictionRepository.LeaderboardRow> rows = predictionRepo.findLeaderboard(matchId);
        List<LeaderboardEntryDto> entries = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i);
            entries.add(new LeaderboardEntryDto(
                    i + 1, r.getUserId(), r.getName(),
                    r.getPoints(), r.getExactHits(), r.getPredictionsCount()
            ));
        }
        return new LeaderboardResponse(matchId, entries);
    }

    @Transactional(readOnly = true)
    public List<PredictionDto> getMyPredictions(String matchId, UUID userId) {
        MatchState state = stateRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state not found"));
        return predictionRepo.findByMatchIdAndMatchRunAndUserIdOrderByInningsDescOverNumberDesc(
                        matchId, state.getMatchRun(), userId)
                .stream()
                .map(PredictionDto::from)
                .toList();
    }
}