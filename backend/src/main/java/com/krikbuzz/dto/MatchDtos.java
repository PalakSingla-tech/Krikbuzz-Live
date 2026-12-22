package com.krikbuzz.dto;

import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.MatchState;

import java.time.Instant;
import java.util.List;

public final class MatchDtos {
    private MatchDtos() {}

    public record ScorecardDto(
            int matchRun,
            int innings,
            String battingTeam,
            String bowlingTeam,
            int runs,
            int wickets,
            int legalBalls,
            String overs,
            double runRate,
            long lastSeq,
            Integer target,
            Integer nextOver,
            int totalOvers
    ) {
        public static ScorecardDto from(MatchState state, Match match) {
            int lb = state.getLegalBalls();
            String overs = (lb / 6) + "." + (lb % 6);
            double runRate = lb == 0 ? 0.0 : Math.round((state.getRuns() / (lb / 6.0)) * 100.0) / 100.0;
            String batting = state.getInnings() == 1 ? match.getTeamA() : match.getTeamB();
            String bowling = state.getInnings() == 1 ? match.getTeamB() : match.getTeamA();
            int rawNext = (lb % 6 == 0) ? (lb / 6) : (lb / 6 + 1);
            Integer nextOver = rawNext < match.getTotalOvers() ? rawNext : null;
            return new ScorecardDto(
                    state.getMatchRun(), state.getInnings(), batting, bowling,
                    state.getRuns(), state.getWickets(), lb, overs, runRate,
                    state.getLastSeq(), state.getTarget(), nextOver, match.getTotalOvers()
            );
        }
    }

    public record MatchSummaryDto(
            String id, String title, String teamA, String teamB,
            String status, int totalOvers, ScorecardDto scorecard
    ) {}

    public record BallDto(
            long seq, int matchRun, int innings, int overNumber, int ballInOver,
            String batsman, String bowler, int runs, boolean legal, String extraType,
            boolean wicket, String wicketType, String commentary, Instant createdAt
    ) {
        public static BallDto from(Ball b) {
            return new BallDto(
                    b.getSeq(), b.getMatchRun(), b.getInnings(), b.getOverNumber(), b.getBallInOver(),
                    b.getBatsman(), b.getBowler(), b.getRuns(), b.isLegal(), b.getExtraType(),
                    b.isWicket(), b.getWicketType(), b.getCommentary(), b.getCreatedAt()
            );
        }
    }

    public record BallEventDto(String type, long seq, BallDto ball, ScorecardDto scorecard) {
        public static BallEventDto of(Ball b, ScorecardDto scorecard) {
            return new BallEventDto("ball", b.getSeq(), BallDto.from(b), scorecard);
        }
    }

    public record BallsResponse(List<BallEventDto> balls) {}

    public record BallInput(
            String batsman,
            String bowler,
            int runs,
            boolean legal,
            String extraType,
            boolean wicket,
            String wicketType
    ) {}

    public record SimulateRequest(
            Integer runs,
            Boolean legal,
            String extraType,
            Boolean wicket,
            String wicketType,
            String batsman,
            String bowler
    ) {}
}