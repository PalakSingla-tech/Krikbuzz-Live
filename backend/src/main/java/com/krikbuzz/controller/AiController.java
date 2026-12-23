package com.krikbuzz.controller;

import com.krikbuzz.dto.AiDtos.AskRequest;
import com.krikbuzz.dto.AiDtos.AskResponse;
import com.krikbuzz.dto.AiDtos.SummaryDto;
import com.krikbuzz.service.AskMatchService;
import com.krikbuzz.service.InningsSummaryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}")
@RequiredArgsConstructor
public class AiController {

    private final AskMatchService askService;
    private final InningsSummaryService summaryService;

    @PostMapping("/ask")
    public AskResponse ask(
            @PathVariable String id,
            @Valid @RequestBody AskRequest req
    ) {
        return askService.ask(id, req.question());
    }

    @GetMapping("/summary")
    public ResponseEntity<SummaryDto> latestSummary(@PathVariable String id) {
        return summaryService.getLatest(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}