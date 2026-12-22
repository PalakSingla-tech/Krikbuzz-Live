package com.krikbuzz.mapper;

import com.krikbuzz.dto.MatchDtos;
import com.krikbuzz.entity.Ball;
import org.springframework.stereotype.Component;

@Component
public class BallMapper {
    public Ball toEntity(String matchId, Long matchRun, Long seq, Integer innings,
                         Integer overNumber, Integer ballInOver, MatchDtos.BallInput input)
    {
        return Ball.builder()
                .matchId(matchId)
                .matchRun(Math.toIntExact(matchRun))
                .seq(seq)
                .innings(innings)
                .overNumber(overNumber)
                .ballInOver(ballInOver)
                .batsman(input.batsman())
                .bowler(input.bowler())
                .runs(input.runs())
                .legal(input.legal())
                .extraType(input.extraType())
                .wicket(input.wicket())
                .wicketType(input.wicketType())
                .build();
    }
}
