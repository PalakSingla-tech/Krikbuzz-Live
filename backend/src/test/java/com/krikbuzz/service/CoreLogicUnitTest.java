package com.krikbuzz.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.krikbuzz.dto.AiDtos.AskResponse;
import com.krikbuzz.dto.MatchDtos.ScorecardDto;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.MatchStateRepository;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CoreLogicUnitTest {

    @Test
    void bucketMappingMatchesContract() {
        assertEquals(0, PredictionScoringService.runsToBucketIndex(0));
        assertEquals(0, PredictionScoringService.runsToBucketIndex(5));
        assertEquals(1, PredictionScoringService.runsToBucketIndex(6));
        assertEquals(1, PredictionScoringService.runsToBucketIndex(10));
        assertEquals(2, PredictionScoringService.runsToBucketIndex(11));
        assertEquals(2, PredictionScoringService.runsToBucketIndex(24));

        assertEquals(0, PredictionScoringService.bucketToIndex("0-5"));
        assertEquals(1, PredictionScoringService.bucketToIndex("6-10"));
        assertEquals(2, PredictionScoringService.bucketToIndex("11+"));
        assertThrows(IllegalArgumentException.class, () -> PredictionScoringService.bucketToIndex("6-9"));
    }

    @Test
    void scorecardComputesOversAndRunRateFromLegalBallsOnly() throws Exception {
        Match match = matchWithTeams("demo", "India", "Australia", 20);
        MatchState state = new MatchState();
        state.setInnings(1);
        state.setRuns(19);
        state.setWickets(1);
        state.setLegalBalls(8); // 1.2 overs
        state.setLastSeq(10); // includes 2 extras

        ScorecardDto sc = ScorecardDto.from(state, match);
        assertEquals("1.2", sc.overs());
        assertEquals(14.25, sc.runRate());
        assertEquals(2, sc.nextOver()); // next unstarted 0-based over
        assertEquals("India", sc.battingTeam());
        assertEquals("Australia", sc.bowlingTeam());

        state.setLegalBalls(120);
        assertNull(ScorecardDto.from(state, match).nextOver());
    }

    @Test
    void matchFactsExcludesWidesFromBatterAndRunOutsFromBowler() throws Exception {
        Match match = matchWithTeams("demo", "India", "Australia", 20);
        MatchState state = new MatchState();
        state.setMatchRun(1);
        state.setInnings(1);

        List<Ball> balls = List.of(
                ball(1, "Virat Kohli", "Pat Cummins", 4, true, null, false, null),
                ball(2, "Virat Kohli", "Pat Cummins", 6, true, null, false, null),
                ball(3, "Virat Kohli", "Pat Cummins", 1, false, "WIDE", false, null),
                ball(4, "Rohit Sharma", "Mitchell Starc", 2, true, null, false, null),
                ball(5, "Rohit Sharma", "Mitchell Starc", 0, true, null, true, "RUN_OUT"),
                ball(6, "Shubman Gill", "Pat Cummins", 0, true, null, true, "BOWLED")
        );

        MatchFactsService factsService = new MatchFactsService();
        MatchFactsService.InningsFacts facts = factsService.compute(match, state, balls);

        assertEquals(13, facts.runs());
        assertEquals(2, facts.wickets());
        assertEquals(5, facts.legalBalls());
        assertEquals("0.5", facts.overs());
        assertEquals(1, facts.fours());
        assertEquals(1, facts.sixes());
        assertEquals(1, facts.wides());
        assertEquals("Virat Kohli", facts.topScorer().name());
        assertEquals(10, facts.topScorer().runs());
        assertEquals(2, facts.topScorer().balls()); // WIDE excluded
        assertEquals("Pat Cummins", facts.topWicketTaker().name());
        assertEquals(1, facts.topWicketTaker().wickets()); // RUN_OUT excluded
    }

    @Test
    void moderationBlocksAbuseAndAllowsBanter() {
        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.generate(anyString())).thenReturn(Optional.of("ALLOW"));
        ModerationService moderation = new ModerationService(gemini);

        assertFalse(moderation.isAllowed("you are an idiot"));
        assertFalse(moderation.isAllowed("go die loser"));
        assertTrue(moderation.isAllowed("What a massive six by Kohli!"));

        when(gemini.generate(anyString())).thenReturn(Optional.of("BLOCK"));
        assertFalse(moderation.isAllowed("subtle harassment phrase"));
    }

    @Test
    void askMatchAnswersDeterministicallyRefusesUnanswerableAndBlocksHallucinatedNumbers() throws Exception {
        MatchRepository matchRepo = mock(MatchRepository.class);
        MatchStateRepository stateRepo = mock(MatchStateRepository.class);
        BallRepository ballRepo = mock(BallRepository.class);
        GeminiClient gemini = mock(GeminiClient.class);

        Match match = matchWithTeams("demo", "India", "Australia", 20);
        MatchState state = new MatchState();
        state.setMatchRun(1);
        state.setInnings(1);

        List<Ball> balls = List.of(
                ball(1, "Virat Kohli", "Pat Cummins", 4, true, null, false, null),
                ball(2, "Virat Kohli", "Pat Cummins", 6, true, null, false, null)
        );

        when(matchRepo.findById("demo")).thenReturn(Optional.of(match));
        when(stateRepo.findById("demo")).thenReturn(Optional.of(state));
        when(ballRepo.findByMatchIdAndMatchRunAndInningsOrderBySeqAsc("demo", 1, 1)).thenReturn(balls);

        AskMatchService askService = new AskMatchService(
                matchRepo, stateRepo, ballRepo, new MatchFactsService(), gemini, JsonMapper.builder().build()
        );

        AskResponse topScorer = askService.ask("demo", "Who is the top scorer?");
        assertTrue(topScorer.answer().contains("Virat Kohli"));
        assertTrue(topScorer.answer().contains("10 runs"));
        verifyNoInteractions(gemini);

        AskResponse refused = askService.ask("demo", "Who will win this match?");
        assertEquals(AskMatchService.REFUSAL, refused.answer());

        // LLM invents "99" which is not in the match facts -> must be refused
        when(gemini.generate(anyString())).thenReturn(Optional.of("Kohli has struck 99 runs in this spell."));
        AskResponse hallucinated = askService.ask("demo", "Tell me an interesting insight about this innings");
        assertEquals(AskMatchService.REFUSAL, hallucinated.answer());

        // LLM cites only grounded numbers -> allowed
        when(gemini.generate(anyString())).thenReturn(Optional.of("Virat Kohli scored 10 runs across 2 legal balls."));
        AskResponse grounded = askService.ask("demo", "Summarize the batter highlight");
        assertEquals("Virat Kohli scored 10 runs across 2 legal balls.", grounded.answer());
    }

    private static Match matchWithTeams(String id, String teamA, String teamB, int totalOvers) throws Exception {
        Match match = new Match();
        setField(match, "id", id);
        setField(match, "title", teamA + " vs " + teamB);
        setField(match, "teamA", teamA);
        setField(match, "teamB", teamB);
        setField(match, "totalOvers", totalOvers);
        return match;
    }

    private static Ball ball(
            long seq, String batsman, String bowler, int runs,
            boolean legal, String extraType, boolean wicket, String wicketType
    ) {
        Ball b = new Ball();
        b.setMatchId("demo");
        b.setMatchRun(1);
        b.setSeq(seq);
        b.setInnings(1);
        b.setOverNumber(0);
        b.setBallInOver((int) seq);
        b.setBatsman(batsman);
        b.setBowler(bowler);
        b.setRuns(runs);
        b.setLegal(legal);
        b.setExtraType(extraType);
        b.setWicket(wicket);
        b.setWicketType(wicketType);
        return b;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
