package org.example.escapehubbackend.service;

import org.example.escapehubbackend.dto.HintRequest;
import org.example.escapehubbackend.dto.HintResponse;
import org.example.escapehubbackend.model.DiaryEntry;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.model.User;
import org.example.escapehubbackend.repository.DiaryEntryRepository;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.example.escapehubbackend.repository.TeamRepository;
import org.example.escapehubbackend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MissionGameplayHintTest {

    private MissionSessionRepository sessionRepository;
    private PuzzleRepository puzzleRepository;
    private DiaryEntryRepository diaryEntryRepository;
    private UserRepository userRepository;
    private TeamRepository teamRepository;
    private MissionGameplayService service;

    private MissionSession session;
    private Puzzle puzzle;

    @BeforeEach
    void setUp() {
        sessionRepository = Mockito.mock(MissionSessionRepository.class);
        puzzleRepository = Mockito.mock(PuzzleRepository.class);
        diaryEntryRepository = Mockito.mock(DiaryEntryRepository.class);
        userRepository = Mockito.mock(UserRepository.class);
        teamRepository = Mockito.mock(TeamRepository.class);

        service = new MissionGameplayService(
                sessionRepository,
                puzzleRepository,
                diaryEntryRepository,
                userRepository,
                teamRepository
        );

        session = new MissionSession(5L, 1L);
        session.setId(100L);

        PuzzleType defaultType = PuzzleType.values()[0];
        puzzle = new Puzzle(1L, "STAGE_1", defaultType, "1234", "CLUE_1", false);
        puzzle.setId(10L);
        puzzle.setHints(new ArrayList<>(List.of("First hint text", "Second hint text")));

        when(sessionRepository.findById(100L)).thenReturn(Optional.of(session));
        when(puzzleRepository.findById(10L)).thenReturn(Optional.of(puzzle));
        when(sessionRepository.save(any(MissionSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diaryEntryRepository.save(any(DiaryEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        User user = new User();
        user.setUsername("giannis");
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
    }

    @Test
    void requestHint_LogsToDiaryAndAppliesPenalty_ThenHandlesExhaustionWithoutError() {
        HintRequest req = new HintRequest();
        req.setUserId(7L);

        HintResponse first = service.requestHint(100L, 10L, req);
        assertEquals("First hint text", first.getHint());
        assertEquals(1, first.getHintNumber());
        assertEquals(1, first.getRemainingHints());
        assertFalse(first.isExhausted());
        assertEquals(30L, first.getPenaltySecondsAdded());
        assertEquals(30L, first.getTotalHintPenaltySeconds());
        assertEquals(1, session.getHintsUsed());
        assertEquals(30L, session.getHintPenaltySeconds());

        HintResponse second = service.requestHint(100L, 10L, req);
        assertEquals("Second hint text", second.getHint());
        assertEquals(2, second.getHintNumber());
        assertEquals(0, second.getRemainingHints());
        assertTrue(second.isExhausted());
        assertEquals(30L, second.getPenaltySecondsAdded());
        assertEquals(60L, second.getTotalHintPenaltySeconds());

        HintResponse thirdWhenExhausted = service.requestHint(100L, 10L, req);
        assertTrue(thirdWhenExhausted.isExhausted());
        assertNull(thirdWhenExhausted.getHint());
        assertEquals(0, thirdWhenExhausted.getRemainingHints());
        assertEquals(0L, thirdWhenExhausted.getPenaltySecondsAdded());
        assertEquals(60L, thirdWhenExhausted.getTotalHintPenaltySeconds());
        assertEquals(2, session.getHintsUsed());

        verify(diaryEntryRepository, times(2)).save(any(DiaryEntry.class));
    }
}
