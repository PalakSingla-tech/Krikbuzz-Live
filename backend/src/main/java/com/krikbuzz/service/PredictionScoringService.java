package com.krikbuzz.service;

import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Prediction;
import com.krikbuzz.event.BallCommittedEvent;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.PredictionRepository;
import com.krikbuzz.websocket.MatchEventPublisher;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Service
@RequiredArgsConstructor
public class PredictionScoringService {

    private final BallRepository ballRepo;
    private final PredictionRepository predictionRepo;
    private final MatchEventPublisher eventPublisher;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBallCommitted(BallCommittedEvent event) {
        if (!event.overCompleted() && !event.inningsCompleted()) {
            return;
        }
        List<Prediction> pending = predictionRepo
                .findByMatchIdAndMatchRunAndInningsAndOverNumberAndScoredFalse(
                        event.matchId(), event.matchRun(), event.innings(), event.overNumber());
        if (pending.isEmpty()) {
            return;
        }

        if (event.overCompleted()) {
            int overRuns = ballRepo.findByMatchIdAndMatchRunAndInningsAndOverNumber(
                            event.matchId(), event.matchRun(), event.innings(), event.overNumber())
                    .stream()
                    .mapToInt(Ball::getRuns)
                    .sum();
            int actualIdx = runsToBucketIndex(overRuns);
            for (Prediction p : pending) {
                int diff = Math.abs(bucketToIndex(p.getBucket()) - actualIdx);
                int pts = (diff == 0) ? 10 : (diff == 1 ? 3 : 0);
                p.setPointsAwarded(pts);
                p.setScored(true);
            }
            log.info("Scored {} predictions for match {} over {} ({} runs)",
                    pending.size(), event.matchId(), event.overNumber(), overRuns);
        } else {
            // Innings ended mid-over (all-out / target chased): void incomplete over predictions
            for (Prediction p : pending) {
                p.setPointsAwarded(null);
                p.setScored(true);
            }
        }
        predictionRepo.saveAll(pending);

        eventPublisher.publish(event.matchId(), Map.of(
                "type", "leaderboard_update",
                "matchId", event.matchId(),
                "innings", event.innings(),
                "over", event.overNumber()
        ));
    }

    public static int runsToBucketIndex(int runs) {
        if (runs <= 5) return 0;
        if (runs <= 10) return 1;
        return 2;
    }

    public static int bucketToIndex(String bucket) {
        return switch (bucket) {
            case "0-5" -> 0;
            case "6-10" -> 1;
            case "11+" -> 2;
            default -> throw new IllegalArgumentException("Unknown bucket: " + bucket);
        };
    }
}