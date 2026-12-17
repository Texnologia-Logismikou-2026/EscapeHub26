package org.example.escapehubbackend.service;

import org.example.escapehubbackend.dto.MissionProgressResponse;
import org.example.escapehubbackend.dto.MissionSessionResponse;
import org.example.escapehubbackend.dto.StartSessionRequest;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.SessionStatus;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MissionSessionService {

    private static final int POINTS_PER_SOLVED_PUZZLE = 100;
    private static final int MISSION_COMPLETION_BONUS = 200;
    private static final int HINT_SCORE_PENALTY = 50;

    private final MissionSessionRepository missionSessionRepository;
    private final PuzzleRepository puzzleRepository;

    public MissionSessionService(
            MissionSessionRepository missionSessionRepository,
            PuzzleRepository puzzleRepository
    ) {
        this.missionSessionRepository = missionSessionRepository;
        this.puzzleRepository = puzzleRepository;
    }

    @Transactional
    public MissionSessionResponse startOrResumeSession(StartSessionRequest request) {
        if (request == null || request.getTeamId() == null || request.getMissionId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId and missionId are required");
        }

        MissionSession session = missionSessionRepository
                .findFirstByTeamIdAndMissionIdAndStatusOrderByStartedAtDesc(
                        request.getTeamId(),
                        request.getMissionId(),
                        SessionStatus.IN_PROGRESS
                )
                .orElseGet(() -> new MissionSession(request.getTeamId(), request.getMissionId()));

        MissionSession saved = missionSessionRepository.save(session);
        return MissionSessionResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public MissionSessionResponse getSession(Long sessionId) {
        MissionSession session = missionSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "MissionSession not found with id: " + sessionId
                ));
        return MissionSessionResponse.fromEntity(session);
    }

    @Transactional
    public MissionSessionResponse abandonSession(Long sessionId) {
        MissionSession session = missionSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "MissionSession not found with id: " + sessionId
                ));
        if (!session.isAbandoned()) {
            session.abandonSession(LocalDateTime.now());
            session = missionSessionRepository.save(session);
        }
        return MissionSessionResponse.fromEntity(session);
    }

    @Transactional
    public void deleteSession(Long sessionId) {
        MissionSession session = missionSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "MissionSession not found with id: " + sessionId
                ));
        missionSessionRepository.delete(session);
    }

    @Transactional(readOnly = true)
    public MissionProgressResponse getMissionProgress(Long teamId, Long missionId) {
        if (teamId == null || missionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId and missionId are required");
        }

        List<Puzzle> missionPuzzles = puzzleRepository.findByMissionId(missionId);
        int totalPuzzles = missionPuzzles != null ? missionPuzzles.size() : 0;

        MissionSession session = missionSessionRepository
                .findFirstByTeamIdAndMissionIdAndStatusOrderByStartedAtDesc(
                        teamId,
                        missionId,
                        SessionStatus.IN_PROGRESS
                )
                .orElseGet(() -> missionSessionRepository
                        .findByTeamIdAndMissionIdOrderByStartedAtDesc(teamId, missionId)
                        .stream()
                        .findFirst()
                        .orElse(null));

        MissionProgressResponse progress = new MissionProgressResponse();
        progress.setTeamId(teamId);
        progress.setMissionId(missionId);
        progress.setTotalPuzzlesCount(totalPuzzles);

        if (session == null) {
            progress.setStatus(SessionStatus.IN_PROGRESS);
            progress.setSolvedPuzzlesCount(0);
            progress.setCompletionPercentage(0.0);
            progress.setAttemptsCount(0);
            progress.setHintsUsed(0);
            progress.setHintPenaltySeconds(0L);
            progress.setElapsedSeconds(0L);
            progress.setEffectiveSeconds(0L);
            progress.setFinalScore(0);
            return progress;
        }

        List<String> solved = session.getSolvedPuzzles() != null ? session.getSolvedPuzzles() : List.of();
        List<String> evidence = session.getUnlockedEvidence() != null ? session.getUnlockedEvidence() : List.of();
        int collabCount = session.getCollaborativeContributions() != null
                ? (int) session.getCollaborativeContributions().stream()
                .filter(entry -> entry != null && !entry.startsWith("part:"))
                .count()
                : 0;
        int solvedCount = solved.size();
        int hintsUsed = session.getHintsUsed();
        long hintPenalty = session.getHintPenaltySeconds();
        long elapsed = session.getDurationSeconds() != null ? session.getDurationSeconds() : 0L;
        long effective = elapsed + hintPenalty;

        double percentage = totalPuzzles > 0
                ? Math.min(100.0, Math.round((solvedCount * 10000.0) / totalPuzzles) / 100.0)
                : (session.isCompleted() ? 100.0 : 0.0);

        int rawScore = solvedCount * POINTS_PER_SOLVED_PUZZLE
                + (session.isCompleted() ? MISSION_COMPLETION_BONUS : 0)
                - (hintsUsed * HINT_SCORE_PENALTY);
        int finalScore = Math.max(0, rawScore);

        progress.setSessionId(session.getId());
        progress.setStatus(session.getStatus());
        progress.setSolvedPuzzlesCount(solvedCount);
        progress.setCompletionPercentage(percentage);
        progress.setSolvedPuzzles(solved);
        progress.setUnlockedEvidence(evidence);
        progress.setAttemptsCount(solvedCount + collabCount + hintsUsed);
        progress.setHintsUsed(hintsUsed);
        progress.setHintPenaltySeconds(hintPenalty);
        progress.setElapsedSeconds(elapsed);
        progress.setEffectiveSeconds(effective);
        progress.setFinalScore(finalScore);
        return progress;
    }
}