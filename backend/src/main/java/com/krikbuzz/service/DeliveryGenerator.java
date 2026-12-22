package com.krikbuzz.service;

import com.krikbuzz.dto.MatchDtos.BallInput;
import com.krikbuzz.entity.MatchState;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

@Component
public class DeliveryGenerator {

    private static final List<String> INDIA_BATTERS = List.of(
            "Rohit Sharma", "Shubman Gill", "Virat Kohli", "Suryakumar Yadav",
            "KL Rahul", "Hardik Pandya", "Ravindra Jadeja", "Axar Patel",
            "Kuldeep Yadav", "Jasprit Bumrah", "Mohammed Siraj"
    );
    private static final List<String> AUS_BATTERS = List.of(
            "Travis Head", "Mitchell Marsh", "Steve Smith", "Marnus Labuschagne",
            "Glenn Maxwell", "Josh Inglis", "Marcus Stoinis", "Pat Cummins",
            "Mitchell Starc", "Adam Zampa", "Josh Hazlewood"
    );
    private static final List<String> INDIA_BOWLERS = List.of(
            "Jasprit Bumrah", "Mohammed Siraj", "Hardik Pandya", "Ravindra Jadeja", "Kuldeep Yadav"
    );
    private static final List<String> AUS_BOWLERS = List.of(
            "Pat Cummins", "Mitchell Starc", "Josh Hazlewood", "Adam Zampa", "Glenn Maxwell"
    );
    private static final List<String> WICKET_TYPES = List.of("BOWLED", "CAUGHT", "LBW", "RUN_OUT");

    public BallInput nextDelivery(MatchState state) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<String> batters = state.getInnings() == 1 ? INDIA_BATTERS : AUS_BATTERS;
        List<String> bowlers = state.getInnings() == 1 ? AUS_BOWLERS : INDIA_BOWLERS;

        int wicketIdx = Math.min(state.getWickets(), batters.size() - 1);
        int strikerIdx = Math.min(wicketIdx + (rng.nextBoolean() && wicketIdx + 1 < batters.size() ? 1 : 0), batters.size() - 1);
        String batsman = batters.get(strikerIdx);
        String bowler = bowlers.get((state.getLegalBalls() / 6) % bowlers.size());

        int roll = rng.nextInt(100);
        if (roll < 28) return new BallInput(batsman, bowler, 0, true, null, false, null);
        if (roll < 56) return new BallInput(batsman, bowler, 1, true, null, false, null);
        if (roll < 68) return new BallInput(batsman, bowler, 2, true, null, false, null);
        if (roll < 71) return new BallInput(batsman, bowler, 3, true, null, false, null);
        if (roll < 82) return new BallInput(batsman, bowler, 4, true, null, false, null);
        if (roll < 89) return new BallInput(batsman, bowler, 6, true, null, false, null);
        if (roll < 93) return new BallInput(batsman, bowler, 1, false, "WIDE", false, null);
        if (roll < 95) return new BallInput(batsman, bowler, 1, false, "NO_BALL", false, null);

        String wType = WICKET_TYPES.get(rng.nextInt(WICKET_TYPES.size()));
        return new BallInput(batsman, bowler, 0, true, null, true, wType);
    }
}