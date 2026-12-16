package org.example.escapehubbackend.engine;

import org.example.escapehubbackend.controller.GlobalExceptionHandler;
import org.example.escapehubbackend.controller.MissionSessionController;
import org.example.escapehubbackend.dto.MissionSessionResponse;
import org.example.escapehubbackend.dto.StartSessionRequest;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.model.SessionStatus;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.example.escapehubbackend.service.MissionSessionService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Task1CoreEngineAndLifecycleTest {

    private List<Puzzle> buildMission2Puzzles() {
        Puzzle p1 = new Puzzle(2L, "m2-puzzle-1", PuzzleType.EXTERNAL_API, "1865", "m2-evidence-3", false, List.of());
        p1.setId(1L);
        Puzzle p2 = new Puzzle(2L, "m2-puzzle-2", PuzzleType.EXTERNAL_API, "France", "m2-evidence-4", false, List.of("m2-evidence-3"));
        p2.setId(2L);
        Puzzle p3 = new Puzzle(2L, "m2-puzzle-3", PuzzleType.EXTERNAL_API, "1851", "m2-evidence-5", false, List.of("m2-evidence-4"));
        p3.setId(3L);
        Puzzle p4 = new Puzzle(2L, "m2-puzzle-4", PuzzleType.COLLABORATIVE, "FRANCE-3716", null, true,
                List.of("m2-evidence-3", "m2-evidence-4", "m2-evidence-5"));
        p4.setId(4L);
        return List.of(p1, p2, p3, p4);
    }

    @Test
    void mission2Chain_BlocksLockedStagesAndUnlocksEvidenceSequentially() {
        MissionRuleEngine engine = new MissionRuleEngine();
        List<Puzzle> puzzles = buildMission2Puzzles();
        MissionSession session = new MissionSession(10L, 2L);
        session.setId(1L);
        LocalDateTime now = LocalDateTime.now();

        // Locked stage 2 must be rejected before stage 1 is solved
        assertThrows(MissionRuleEngine.PuzzleLockedException.class, () ->
                engine.evaluateAttempt(session, puzzles.get(1), puzzles,
                        new PuzzleAttemptContext(101L, "France", null, Map.of(), 2), now));

        // Solve stage 1 -> unlocks m2-evidence-3 & stage 2
        var r1 = engine.evaluateAttempt(session, puzzles.get(0), puzzles,
                new PuzzleAttemptContext(101L, "1865", null, Map.of(), 2), now);
        assertTrue(r1.solved());
        assertEquals("m2-evidence-3", r1.revealedClue());
        assertEquals(List.of("m2-puzzle-2"), r1.newlyUnlockedPuzzles().stream().map(Puzzle::getCode).toList());

        // Solve stage 2 -> unlocks m2-evidence-4 & stage 3
        var r2 = engine.evaluateAttempt(session, puzzles.get(1), puzzles,
                new PuzzleAttemptContext(101L, "france", null, Map.of(), 2), now);
        assertTrue(r2.solved());
        assertEquals(List.of("m2-puzzle-3"), r2.newlyUnlockedPuzzles().stream().map(Puzzle::getCode).toList());

        // Solve stage 3 -> unlocks m2-evidence-5 & final collaborative stage 4
        var r3 = engine.evaluateAttempt(session, puzzles.get(2), puzzles,
                new PuzzleAttemptContext(102L, "1851", null, Map.of(), 2), now);
        assertTrue(r3.solved());
        assertEquals(List.of("m2-puzzle-4"), r3.newlyUnlockedPuzzles().stream().map(Puzzle::getCode).toList());
        assertFalse(session.isCompleted());
    }

    @Test
    void asymmetricCoop_RequiresDistinctPlayersAndComplementaryParts_WithSoloFallback() {
        MissionRuleEngine engine = new MissionRuleEngine();
        List<Puzzle> puzzles = buildMission2Puzzles();
        Puzzle finalPuzzle = puzzles.get(3);
        LocalDateTime now = LocalDateTime.now();

        // Scenario 1: Co-op asymmetric parts from 2 distinct players
        MissionSession coopSession = new MissionSession(10L, 2L);
        coopSession.setId(2L);
        coopSession.getUnlockedEvidence().addAll(List.of("m2-evidence-3", "m2-evidence-4", "m2-evidence-5"));

        var p1Part = engine.evaluateAttempt(coopSession, finalPuzzle, puzzles,
                new PuzzleAttemptContext(101L, "FRANCE", null, Map.of(), 2), now);
        assertFalse(p1Part.solved());

        // Second player submits the SAME part -> still not solved because 3716 is missing
        var p2SamePart = engine.evaluateAttempt(coopSession, finalPuzzle, puzzles,
                new PuzzleAttemptContext(102L, "FRANCE", null, Map.of(), 2), now);
        assertFalse(p2SamePart.solved());

        // Second player submits complementary part 3716 -> solved & mission completed
        var p2OtherPart = engine.evaluateAttempt(coopSession, finalPuzzle, puzzles,
                new PuzzleAttemptContext(102L, "3716", null, Map.of(), 2), now);
        assertTrue(p2OtherPart.solved());
        assertTrue(p2OtherPart.missionCompleted());
        assertEquals(SessionStatus.COMPLETED, coopSession.getStatus());

        // Public DTO must hide internal "part:" tracking entries
        MissionSessionResponse dto = MissionSessionResponse.fromEntity(coopSession);
        assertTrue(dto.getCollaborativeContributions().stream().noneMatch(e -> e.startsWith("part:")));
        assertEquals(2, dto.getCollaborativeContributions().size());

        // Scenario 2: Solo fallback with full code
        MissionSession soloSession = new MissionSession(11L, 2L);
        soloSession.setId(3L);
        soloSession.getUnlockedEvidence().addAll(List.of("m2-evidence-3", "m2-evidence-4", "m2-evidence-5"));

        var soloResult = engine.evaluateAttempt(soloSession, finalPuzzle, puzzles,
                new PuzzleAttemptContext(201L, "FRANCE-3716", null, Map.of(), 1), now);
        assertTrue(soloResult.solved());
        assertTrue(soloResult.missionCompleted());
    }

    @Test
    void abandonedSession_RejectsFurtherAttemptsAndAllowsFreshSession() {
        MissionRuleEngine engine = new MissionRuleEngine();
        List<Puzzle> puzzles = buildMission2Puzzles();

        MissionSessionRepository sessionRepo = Mockito.mock(MissionSessionRepository.class);
        PuzzleRepository puzzleRepo = Mockito.mock(PuzzleRepository.class);
        MissionSessionService service = new MissionSessionService(sessionRepo, puzzleRepo);

        MissionSession existing = new MissionSession(10L, 2L);
        existing.setId(50L);
        when(sessionRepo.findById(50L)).thenReturn(Optional.of(existing));
        when(sessionRepo.save(any(MissionSession.class))).thenAnswer(inv -> inv.getArgument(0));

        MissionSessionResponse abandoned = service.abandonSession(50L);
        assertEquals(SessionStatus.ABANDONED, abandoned.getStatus());
        assertNotNull(abandoned.getCompletedAt());

        assertThrows(IllegalStateException.class, () ->
                engine.evaluateAttempt(existing, puzzles.get(0), puzzles,
                        new PuzzleAttemptContext(101L, "1865", null, Map.of(), 1), LocalDateTime.now()));

        // Starting a session after abandon must create a fresh IN_PROGRESS session
        when(sessionRepo.findFirstByTeamIdAndMissionIdAndStatusOrderByStartedAtDesc(10L, 2L, SessionStatus.IN_PROGRESS))
                .thenReturn(Optional.empty());
        StartSessionRequest req = new StartSessionRequest();
        req.setTeamId(10L);
        req.setMissionId(2L);
        MissionSessionResponse fresh = service.startOrResumeSession(req);
        assertEquals(SessionStatus.IN_PROGRESS, fresh.getStatus());
        assertTrue(fresh.getSolvedPuzzles().isEmpty());
    }

    @Test
    void sessionController_SupportsAbandonDeleteAndPreserves404Status() throws Exception {
        MissionSessionService sessionService = Mockito.mock(MissionSessionService.class);
        MissionSessionController controller = new MissionSessionController(sessionService);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        MissionSessionResponse abandonedDto = new MissionSessionResponse();
        abandonedDto.setId(77L);
        abandonedDto.setStatus(SessionStatus.ABANDONED);
        when(sessionService.abandonSession(77L)).thenReturn(abandonedDto);
        when(sessionService.getSession(999L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "MissionSession not found with id: 999"));

        mockMvc.perform(post("/api/sessions/77/abandon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"));

        mockMvc.perform(delete("/api/sessions/77"))
                .andExpect(status().isNoContent());
        verify(sessionService).deleteSession(77L);

        mockMvc.perform(get("/api/sessions/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("MissionSession not found with id: 999"));
    }
}