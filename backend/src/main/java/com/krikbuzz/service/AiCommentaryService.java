package com.krikbuzz.service;

import com.krikbuzz.dto.AiDtos.CommentaryEventDto;
import com.krikbuzz.dto.MatchDtos.BallDto;
import com.krikbuzz.dto.MatchDtos.ScorecardDto;
import com.krikbuzz.event.BallCommittedEvent;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.websocket.MatchEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiCommentaryService {

    private final GeminiClient geminiClient;
    private final BallRepository ballRepo;
    private final MatchEventPublisher eventPublisher;
    private final InningsSummaryService summaryService;
    private final TransactionTemplate transactionTemplate;

    @Async("aiExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBallCommitted(BallCommittedEvent event) {
        try {
            BallDto ball = event.event().ball();
            ScorecardDto sc = event.event().scorecard();
            String text = generateOneLiner(ball, sc);

            transactionTemplate.executeWithoutResult(status ->
                    ballRepo.updateCommentary(event.matchId(), ball.seq(), text));

            eventPublisher.publish(event.matchId(), CommentaryEventDto.of(event.matchId(), ball.seq(), text));

            if (event.inningsCompleted()) {
                summaryService.generateAndSave(event.matchId(), event.matchRun(), event.innings());
            }
        } catch (Exception ex) {
            log.warn("Async AI task failed for ball seq {}: {}", event.event().seq(), ex.getMessage());
        }
    }

    private String generateOneLiner(BallDto ball, ScorecardDto sc) {
        String fallback = buildFallback(ball);
        String prompt = """
                Write EXACTLY ONE energetic cricket commentary sentence (max 22 words).
                Use ONLY the facts below. Do NOT invent shots, crowd details, speeds, or extra stats.

                Over: %d.%d
                Bowler: %s
                Batsman: %s
                Runs: %d
                Legal delivery: %s
                Extra: %s
                Wicket: %s (%s)
                Score now: %d/%d (%s overs)
                """.formatted(
                ball.overNumber(), ball.ballInOver(),
                ball.bowler(), ball.batsman(), ball.runs(),
                ball.legal(), ball.extraType() != null ? ball.extraType() : "none",
                ball.wicket(), ball.wicketType() != null ? ball.wicketType() : "none",
                sc.runs(), sc.wickets(), sc.overs()
        );
        return geminiClient.generate(prompt)
                .map(line -> line.replace("\n", " ").trim())
                .filter(line -> !line.isEmpty() && line.length() <= 240)
                .orElse(fallback);
    }

    private String buildFallback(BallDto b) {
        String prefix = b.overNumber() + "." + b.ballInOver() + " " + b.bowler() + " to " + b.batsman() + ", ";
        if (b.wicket()) {
            String type = b.wicketType() != null ? b.wicketType() : "OUT";
            return prefix + "WICKET! " + b.batsman() + " is dismissed (" + type + ").";
        }
        if ("WIDE".equals(b.extraType())) return prefix + "wide ball, +" + b.runs() + " extra run.";
        if ("NO_BALL".equals(b.extraType())) return prefix + "no ball, +" + b.runs() + " extra run.";
        return switch (b.runs()) {
            case 0 -> prefix + "dot ball, no run.";
            case 1 -> prefix + "single taken.";
            case 4 -> prefix + "FOUR! Smashed to the boundary.";
            case 6 -> prefix + "SIX! Clears the rope cleanly.";
            default -> prefix + b.runs() + " runs added to the total.";
        };
    }
}