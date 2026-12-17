package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.dto.MissionProgressResponse;
import org.example.escapehubbackend.dto.MissionSessionResponse;
import org.example.escapehubbackend.dto.StartSessionRequest;
import org.example.escapehubbackend.service.MissionSessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sessions")
public class MissionSessionController {

    private final MissionSessionService missionSessionService;

    public MissionSessionController(MissionSessionService missionSessionService) {
        this.missionSessionService = missionSessionService;
    }

    @PostMapping({"", "/start"})
    public ResponseEntity<MissionSessionResponse> startOrResumeSession(@RequestBody StartSessionRequest request) {
        MissionSessionResponse response = missionSessionService.startOrResumeSession(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/progress")
    public ResponseEntity<MissionProgressResponse> getProgressByQuery(
            @RequestParam Long teamId,
            @RequestParam Long missionId
    ) {
        MissionProgressResponse response = missionSessionService.getMissionProgress(teamId, missionId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/teams/{teamId}/missions/{missionId}/progress")
    public ResponseEntity<MissionProgressResponse> getProgressByPath(
            @PathVariable Long teamId,
            @PathVariable Long missionId
    ) {
        MissionProgressResponse response = missionSessionService.getMissionProgress(teamId, missionId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<MissionSessionResponse> getSession(@PathVariable Long sessionId) {
        MissionSessionResponse response = missionSessionService.getSession(sessionId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{sessionId}/abandon")
    public ResponseEntity<MissionSessionResponse> abandonSession(@PathVariable Long sessionId) {
        MissionSessionResponse response = missionSessionService.abandonSession(sessionId);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable Long sessionId) {
        missionSessionService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }
}