package com.krikbuzz.service;

import com.krikbuzz.dto.MatchDtos;
import com.krikbuzz.dto.MatchDtos.*;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;
import com.krikbuzz.event.BallCommittedEvent;
import com.krikbuzz.mapper.BallMapper;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.MatchStateRepository;
import java.time.Instant;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRepository matchRepo;
    private final MatchStateRepository stateRepo;
    private final BallRepository ballRepo;
    private final DeliveryGenerator generator;
    private final ApplicationEventPublisher eventPublisher;
    private final BallMapper ballMapper;

    @Transactional(readOnly = true)
    public List<MatchSummaryDto> listMatches() {
        return matchRepo.findAll().stream()
                .map(m -> {
                    MatchState s = stateRepo.findById(m.getId())
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state missing"));
                    return new MatchSummaryDto(
                            m.getId(), m.getTitle(), m.getTeamA(), m.getTeamB(),
                            m.getStatus(), m.getTotalOvers(), ScorecardDto.from(s, m)
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public BallsResponse getBallsSince(String matchId, long since) {
        Match match = findMatch(matchId);
        MatchState state = stateRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state missing"));
        ScorecardDto scorecard = ScorecardDto.from(state, match);
        List<BallEventDto> balls = ballRepo.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(matchId, Math.max(0, since))
                .stream()
                .map(b -> BallEventDto.of(b, scorecard))
                .toList();
        return new BallsResponse(balls);
    }

    @Transactional
    public BallEventDto simulateOne(String matchId, SimulateRequest req) {
        Match match = findMatch(matchId);
        MatchState state = lockState(matchId);
        if (isInningsComplete(state, match)) {
            advanceInningsOrReset(state);
        }
        BallInput input = (req == null)
                ? generator.nextDelivery(state)
                : toBallInput(req, generator.nextDelivery(state));
        return applyBall(match, state, input);
    }

    @Transactional
    public BallEventDto recordNextGeneratedBall(String matchId) {
        return simulateOne(matchId, null);
    }

    private BallEventDto applyBall(Match match, MatchState state, BallInput input) {
        if (input.runs() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "runs must be >= 0");
        }
        long seq = state.getLastSeq() + 1;
        int overNumber = state.getLegalBalls() / 6;
        int ballInOver = (state.getLegalBalls() % 6) + 1;

        Ball ball = ballMapper.toEntity(match.getId(), (long) state.getMatchRun(), seq, state.getInnings(),
                overNumber, ballInOver, input);

        ball = ballRepo.save(ball);

        state.setLastSeq(seq);
        state.setRuns(state.getRuns() + input.runs());
        if (input.wicket()) {
            state.setWickets(state.getWickets() + 1);
        }
        if (input.legal()) {
            state.setLegalBalls(state.getLegalBalls() + 1);
        }
        state.setUpdatedAt(Instant.now());

        boolean overCompleted = input.legal() && state.getLegalBalls() % 6 == 0;
        boolean inningsCompleted = isInningsComplete(state, match);

        ScorecardDto scorecard = ScorecardDto.from(state, match);
        BallEventDto eventDto = BallEventDto.of(ball, scorecard);

        // Published INSIDE transaction so AFTER_COMMIT listeners fire reliably
        eventPublisher.publishEvent(new BallCommittedEvent(
                match.getId(), ball.getMatchRun(), ball.getInnings(),
                overNumber, overCompleted, inningsCompleted, eventDto
        ));
        return eventDto;
    }

    private boolean isInningsComplete(MatchState state, Match match) {
        boolean oversDone = state.getLegalBalls() >= match.getTotalOvers() * 6;
        boolean allOut = state.getWickets() >= 10;
        boolean targetChased = state.getInnings() == 2
                && state.getTarget() != null
                && state.getRuns() >= state.getTarget();
        return oversDone || allOut || targetChased;
    }

    private void advanceInningsOrReset(MatchState state) {
        if (state.getInnings() == 1) {
            state.setTarget(state.getRuns() + 1);
            state.setInnings(2);
        } else {
            // Loop forever with monotonic seq by bumping match_run
            state.setMatchRun(state.getMatchRun() + 1);
            state.setInnings(1);
            state.setTarget(null);
        }
        state.setRuns(0);
        state.setWickets(0);
        state.setLegalBalls(0);
        state.setUpdatedAt(Instant.now());
    }

    private BallInput toBallInput(SimulateRequest req, BallInput fallback) {
        boolean isExtra = "WIDE".equals(req.extraType()) || "NO_BALL".equals(req.extraType());
        boolean legal = req.legal() != null ? req.legal() : !isExtra;
        return new BallInput(
                req.batsman() != null && !req.batsman().isBlank() ? req.batsman().trim() : fallback.batsman(),
                req.bowler() != null && !req.bowler().isBlank() ? req.bowler().trim() : fallback.bowler(),
                req.runs() != null ? req.runs() : fallback.runs(),
                legal,
                req.extraType() != null ? req.extraType() : null,
                req.wicket() != null ? req.wicket() : false,
                req.wicketType() != null ? req.wicketType() : null
        );
    }

    private Match findMatch(String matchId) {
        return matchRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    }

    private MatchState lockState(String matchId) {
        return stateRepo.findForUpdate(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state not found"));
    }
}