package org.example.escapehubbackend.service;

import org.example.escapehubbackend.dto.MissionProgressResponse;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.model.SessionStatus;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class MissionProgressServiceTest {

    @Test
    void getMissionProgress_CalculatesMetricsPenaltiesAndFinalScore() {
        MissionSessionRepository sessionRepo = Mockito.mock(MissionSessionRepository.class);
        PuzzleRepository puzzleRepo = Mockito.mock(PuzzleRepository.class);
        MissionSessionService service = new MissionSessionService(sessionRepo, puzzleRepo);

        PuzzleType type = PuzzleType.values()[0];
        Puzzle p1 = new Puzzle(1L, "P1", type, "A", "C1", false);
        Puzzle p2 = new Puzzle(1L, "P2", type, "B", "C2", true);
        when(puzzleRepo.findByMissionId(1L)).thenReturn(List.of(p1, p2));

        MissionSession session = new MissionSession(3L, 1L);
        session.setId(50L);
        session.setStatus(SessionStatus.COMPLETED);
        session.setStartedAt(LocalDateTime.now().minusSeconds(120));
        session.setCompletedAt(LocalDateTime.now().minusSeconds(20));
        session.setSolvedPuzzles(List.of("P1", "P2"));
        session.setUnlockedEvidence(List.of("C1"));
        session.setCollaborativeContributions(Set.of("1:u1", "2:u2"));
        session.setHintsUsed(2);
        session.setHintPenaltySeconds(60L);

        when(sessionRepo.findFirstByTeamIdAndMissionIdAndStatusOrderByStartedAtDesc(3L, 1L, SessionStatus.IN_PROGRESS))
                .thenReturn(Optional.of(session));

        MissionProgressResponse progress = service.getMissionProgress(3L, 1L);
        assertEquals(50L, progress.getSessionId());
        assertEquals(SessionStatus.COMPLETED, progress.getStatus());
        assertEquals(2, progress.getSolvedPuzzlesCount());
        assertEquals(2, progress.getTotalPuzzlesCount());
        assertEquals(100.0, progress.getCompletionPercentage());
        assertEquals(2, progress.getHintsUsed());
        assertEquals(60L, progress.getHintPenaltySeconds());
        assertEquals(6, progress.getAttemptsCount());
        assertTrue(progress.getElapsedSeconds() >= 95L && progress.getElapsedSeconds() <= 105L);
        assertEquals(progress.getElapsedSeconds() + 60L, progress.getEffectiveSeconds());
        assertEquals(300, progress.getFinalScore());
    }
}
