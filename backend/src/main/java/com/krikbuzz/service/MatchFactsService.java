package com.krikbuzz.service;

import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import org.springframework.stereotype.Service;

@Service
public class MatchFactsService {

    public record BatterStat(String name, int runs, int balls, int fours, int sixes) {}
    public record BowlerStat(String name, int wickets, int runsConceded, int legalBalls) {}

    public record InningsFacts(
            int matchRun,
            int innings,
            String battingTeam,
            String bowlingTeam,
            int runs,
            int wickets,
            int legalBalls,
            String overs,
            double runRate,
            Integer target,
            int fours,
            int sixes,
            int wides,
            int noBalls,
            int totalExtras,
            BatterStat topScorer,
            BowlerStat topWicketTaker,
            List<String> recentBalls,
            int ballCount
    ) {
        public Set<String> allowedNumberTokens() {
            Set<String> tokens = new HashSet<>();
            addInt(tokens, matchRun);
            addInt(tokens, innings);
            addInt(tokens, runs);
            addInt(tokens, wickets);
            addInt(tokens, legalBalls);
            addInt(tokens, legalBalls / 6);
            addInt(tokens, legalBalls % 6);
            addInt(tokens, fours);
            addInt(tokens, sixes);
            addInt(tokens, wides);
            addInt(tokens, noBalls);
            addInt(tokens, totalExtras);
            addInt(tokens, ballCount);
            tokens.add(overs);
            tokens.add(String.valueOf(runRate));
            tokens.add(String.format("%.2f", runRate));
            tokens.add(String.format("%.1f", runRate));
            if (target != null) addInt(tokens, target);
            if (topScorer != null) {
                addInt(tokens, topScorer.runs());
                addInt(tokens, topScorer.balls());
                addInt(tokens, topScorer.fours());
                addInt(tokens, topScorer.sixes());
            }
            if (topWicketTaker != null) {
                addInt(tokens, topWicketTaker.wickets());
                addInt(tokens, topWicketTaker.runsConceded());
                addInt(tokens, topWicketTaker.legalBalls());
            }
            return tokens;
        }

        private static void addInt(Set<String> set, int v) {
            set.add(String.valueOf(v));
        }
    }

    public InningsFacts compute(Match match, MatchState state, List<Ball> inningsBalls) {
        int runs = 0, wickets = 0, legalBalls = 0, fours = 0, sixes = 0, wides = 0, noBalls = 0;
        Map<String, int[]> batters = new HashMap<>(); // [runs, balls, fours, sixes]
        Map<String, int[]> bowlers = new HashMap<>(); // [wickets, runsConceded, legalBalls]

        for (Ball b : inningsBalls) {
            runs += b.getRuns();
            if (b.isWicket()) wickets++;
            if (b.isLegal()) legalBalls++;

            boolean isWide = "WIDE".equals(b.getExtraType());
            boolean isNoBall = "NO_BALL".equals(b.getExtraType());
            if (isWide) wides++;
            if (isNoBall) noBalls++;

            int[] bs = batters.computeIfAbsent(b.getBatsman(), k -> new int[4]);
            if (!isWide) {
                int batRuns = isNoBall ? Math.max(0, b.getRuns() - 1) : b.getRuns();
                bs[0] += batRuns;
                if (b.isLegal()) bs[1]++;
                if (batRuns == 4) { bs[2]++; fours++; }
                if (batRuns == 6) { bs[3]++; sixes++; }
            }

            int[] bw = bowlers.computeIfAbsent(b.getBowler(), k -> new int[3]);
            if (b.isWicket() && !"RUN_OUT".equals(b.getWicketType())) bw[0]++;
            bw[1] += b.getRuns();
            if (b.isLegal()) bw[2]++;
        }

        BatterStat topScorer = batters.entrySet().stream()
                .map(e -> new BatterStat(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3]))
                .max(Comparator.comparingInt(BatterStat::runs).thenComparing(BatterStat::name))
                .orElse(null);

        BowlerStat topBowler = bowlers.entrySet().stream()
                .map(e -> new BowlerStat(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
                .max(Comparator.comparingInt(BowlerStat::wickets).thenComparingInt(s -> -s.runsConceded()))
                .orElse(null);

        int from = Math.max(0, inningsBalls.size() - 5);
        List<String> recent = inningsBalls.subList(from, inningsBalls.size()).stream()
                .map(b -> b.getOverNumber() + "." + b.getBallInOver() + " " + b.getBowler()
                        + " to " + b.getBatsman() + ": " + describeOutcome(b))
                .toList();

        String overs = (legalBalls / 6) + "." + (legalBalls % 6);
        double runRate = legalBalls == 0 ? 0.0 : Math.round((runs / (legalBalls / 6.0)) * 100.0) / 100.0;
        String batting = state.getInnings() == 1 ? match.getTeamA() : match.getTeamB();
        String bowling = state.getInnings() == 1 ? match.getTeamB() : match.getTeamA();

        return new InningsFacts(
                state.getMatchRun(), state.getInnings(), batting, bowling,
                runs, wickets, legalBalls, overs, runRate, state.getTarget(),
                fours, sixes, wides, noBalls, wides + noBalls,
                topScorer, topBowler, recent, inningsBalls.size()
        );
    }

    public static String describeOutcome(Ball b) {
        if (b.isWicket()) return "WICKET (" + (b.getWicketType() != null ? b.getWicketType() : "OUT") + ")";
        if ("WIDE".equals(b.getExtraType())) return "WIDE (+" + b.getRuns() + ")";
        if ("NO_BALL".equals(b.getExtraType())) return "NO BALL (+" + b.getRuns() + ")";
        if (b.getRuns() == 0) return "dot ball";
        if (b.getRuns() == 4) return "FOUR";
        if (b.getRuns() == 6) return "SIX";
        return b.getRuns() + (b.getRuns() == 1 ? " run" : " runs");
    }
}