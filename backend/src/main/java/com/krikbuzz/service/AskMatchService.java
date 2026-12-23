package com.krikbuzz.service;

import com.krikbuzz.dto.AiDtos.AskResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.service.MatchFactsService.InningsFacts;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class AskMatchService {

    static final String REFUSAL = "I don't have enough data from this match to answer that.";

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");
    private static final List<String> UNANSWERABLE_KEYWORDS = List.of(
            "who will win", "predict winner", "going to win", "weather", "rain",
            "pitch", "umpire", "stadium", "crowd", "toss", "injury", "next match",
            "last year", "world cup", "salary", "net worth", "coach", "venue", "attendance", "age"
    );

    private final MatchRepository matchRepo;
    private final MatchStateRepository stateRepo;
    private final BallRepository ballRepo;
    private final MatchFactsService factsService;
    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public AskResponse ask(String matchId, String question) {
        Match match = matchRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
        MatchState state = stateRepo.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match state not found"));

        String q = question.toLowerCase(Locale.ROOT).trim();
        for (String banned : UNANSWERABLE_KEYWORDS) {
            if (q.contains(banned)) {
                return new AskResponse(REFUSAL);
            }
        }

        List<Ball> balls = ballRepo.findByMatchIdAndMatchRunAndInningsOrderBySeqAsc(
                matchId, state.getMatchRun(), state.getInnings());
        if (balls.isEmpty()) {
            return new AskResponse(REFUSAL);
        }

        InningsFacts facts = factsService.compute(match, state, balls);
        Optional<String> deterministic = tryDeterministicAnswer(q, facts);
        if (deterministic.isPresent()) {
            return new AskResponse(deterministic.get());
        }

        String factsJson = objectMapper.writeValueAsString(facts);
        String prompt = """
                You are Krikbuzz Live's match analyst.
                Answer the user's question in 1-2 short sentences using ONLY the Facts JSON below.
                Do NOT invent or estimate any number, player, or event.
                If the Facts JSON cannot answer the question, respond EXACTLY:
                %s

                Facts JSON:
                %s

                Question: %s
                """.formatted(REFUSAL, factsJson, question);

        Optional<String> aiAnswer = geminiClient.generate(prompt);
        if (aiAnswer.isEmpty()) {
            return new AskResponse(REFUSAL);
        }
        String answer = aiAnswer.get().trim();
        if (answer.isEmpty() || !allNumbersGrounded(answer, facts.allowedNumberTokens())) {
            return new AskResponse(REFUSAL);
        }
        return new AskResponse(answer);
    }

    private Optional<String> tryDeterministicAnswer(String q, InningsFacts f) {
        if (q.contains("top scorer") || q.contains("highest scorer") || q.contains("most runs")
                || q.contains("leading run") || q.contains("who scored the most")) {
            if (f.topScorer() == null) return Optional.of(REFUSAL);
            return Optional.of(f.topScorer().name() + " is the top scorer with "
                    + f.topScorer().runs() + " runs off " + f.topScorer().balls() + " balls ("
                    + f.topScorer().fours() + " fours, " + f.topScorer().sixes() + " sixes).");
        }
        if (q.contains("top wicket") || q.contains("most wickets") || q.contains("best bowler")
                || q.contains("leading wicket")) {
            if (f.topWicketTaker() == null) return Optional.of(REFUSAL);
            return Optional.of(f.topWicketTaker().name() + " is the top wicket-taker with "
                    + f.topWicketTaker().wickets() + " wickets for " + f.topWicketTaker().runsConceded() + " runs.");
        }
        if (q.contains("six")) {
            return Optional.of("There have been " + f.sixes() + " sixes hit in this innings so far.");
        }
        if (q.contains("four") || q.contains("boundar")) {
            return Optional.of("There have been " + f.fours() + " fours hit in this innings so far.");
        }
        if (q.contains("wide") || q.contains("no ball") || q.contains("extra")) {
            return Optional.of("There have been " + f.totalExtras() + " extras so far ("
                    + f.wides() + " wides, " + f.noBalls() + " no balls).");
        }
        if (q.contains("run rate")) {
            return Optional.of(f.battingTeam() + "'s current run rate is " + String.format("%.2f", f.runRate()) + ".");
        }
        if (q.contains("last ball") || q.contains("recent")) {
            return Optional.of("Recent balls: " + String.join(" | ", f.recentBalls()) + ".");
        }
        if (q.contains("score") || q.contains("wickets") || q.contains("overs") || q.contains("target")) {
            String targetPart = f.target() != null ? " Target is " + f.target() + "." : "";
            return Optional.of(f.battingTeam() + " are " + f.runs() + "/" + f.wickets()
                    + " in " + f.overs() + " overs (run rate " + String.format("%.2f", f.runRate()) + ")." + targetPart);
        }
        return Optional.empty();
    }

    private boolean allNumbersGrounded(String answer, Set<String> allowedTokens) {
        Matcher m = NUMBER_PATTERN.matcher(answer);
        while (m.find()) {
            String num = m.group();
            if (!allowedTokens.contains(num)) {
                return false;
            }
        }
        return true;
    }
}