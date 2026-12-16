package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.dto.HintRequest;
import org.example.escapehubbackend.dto.HintResponse;
import org.example.escapehubbackend.dto.PuzzleAttemptRequest;
import org.example.escapehubbackend.dto.PuzzleAttemptResponse;
import org.example.escapehubbackend.service.MissionGameplayService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sessions")
public class MissionGameplayController {

    private final MissionGameplayService gameplayService;

    public MissionGameplayController(MissionGameplayService gameplayService) {
        this.gameplayService = gameplayService;
    }

    @PostMapping("/{sessionId}/stages/{stageId}/hint")
    public ResponseEntity<HintResponse> requestStageHint(
            @PathVariable Long sessionId,
            @PathVariable Long stageId,
            @RequestBody(required = false) HintRequest request
    ) {
        HintResponse response = gameplayService.requestHint(sessionId, stageId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{sessionId}/puzzles/{puzzleId}/hint")
    public ResponseEntity<HintResponse> requestPuzzleHint(
            @PathVariable Long sessionId,
            @PathVariable Long puzzleId,
            @RequestBody(required = false) HintRequest request
    ) {
        HintResponse response = gameplayService.requestHint(sessionId, puzzleId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{sessionId}/puzzles/{puzzleId}/attempt")
    public ResponseEntity<PuzzleAttemptResponse> submitPuzzleAttempt(
            @PathVariable Long sessionId,
            @PathVariable Long puzzleId,
            @RequestBody(required = false) PuzzleAttemptRequest request
    ) {
        PuzzleAttemptResponse response = gameplayService.submitAttempt(sessionId, puzzleId, request);
        return ResponseEntity.ok(response);
    }
}
