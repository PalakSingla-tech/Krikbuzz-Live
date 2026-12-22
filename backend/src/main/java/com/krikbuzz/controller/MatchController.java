package com.krikbuzz.controller;

import com.krikbuzz.dto.MatchDtos.BallEventDto;
import com.krikbuzz.dto.MatchDtos.BallsResponse;
import com.krikbuzz.dto.MatchDtos.MatchSummaryDto;
import com.krikbuzz.dto.MatchDtos.SimulateRequest;
import com.krikbuzz.service.MatchService;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;

    @GetMapping
    public List<MatchSummaryDto> listMatches() {
        return matchService.listMatches();
    }

    @GetMapping("/{id}/balls")
    public BallsResponse getBalls(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") long since
    ) {
        return matchService.getBallsSince(id, since);
    }

    @PostMapping("/{id}/simulate")
    public BallEventDto simulate(
            @PathVariable String id,
            @RequestBody(required = false) SimulateRequest req
    ) {
        return matchService.simulateOne(id, req);
    }
}