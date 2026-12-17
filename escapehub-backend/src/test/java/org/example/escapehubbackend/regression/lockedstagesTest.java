package org.example.escapehubbackend.regression;

import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.engine.MissionRuleEngine;
import org.example.escapehubbackend.engine.PuzzleAttemptContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class lockedstagesTest {

    private MissionRuleEngine ruleEngine;
    private MissionSession session;
    private Puzzle stage1;
    private Puzzle stage2;
    private Puzzle stage3;
    private List<Puzzle> puzzles;

    @BeforeEach
    void setUp() {
        ruleEngine = new MissionRuleEngine();

        session = new MissionSession(1L, 1L);

        stage1 = new Puzzle(
                1L, "stage-1", PuzzleType.EXTERNAL_API,
                "1865", "clue-1", false, List.of()
        );
        stage1.setId(101L);

        stage2 = new Puzzle(
                1L, "stage-2", PuzzleType.EXTERNAL_API,
                "FRANCE", "clue-2", false, List.of("clue-1")
        );
        stage2.setId(102L);

        stage3 = new Puzzle(
                1L, "stage-3", PuzzleType.EXTERNAL_API,
                "1851", "clue-3", false, List.of("clue-2")
        );
        stage3.setId(103L);

        puzzles = List.of(stage1, stage2, stage3);
    }

    @Test
    void shouldKeepStage2LockedBeforeStage1IsSolved() {

        System.out.println("Solved puzzles: " + session.getSolvedPuzzles());
        System.out.println("Unlocked evidence: " + session.getUnlockedEvidence());
        System.out.println("Unlocked puzzle IDs: " + session.getUnlockedPuzzleIds());
        System.out.println("Stage 2 required clues: " + stage2.getRequiredClues());

        assertThrows(
                MissionRuleEngine.PuzzleLockedException.class,
                () -> ruleEngine.evaluateAttempt(
                        session,
                        stage2,
                        puzzles,
                        new PuzzleAttemptContext(1L, "FRANCE", null, null),
                        LocalDateTime.now()
                )
        );
    }

    @Test
    void shouldUnlockStage2AfterSolvingStage1() {
        MissionRuleEngine.AttemptOutcome firstOutcome = ruleEngine.evaluateAttempt(
                session,
                stage1,
                puzzles,
                new PuzzleAttemptContext(1L, "1865", null, null),
                LocalDateTime.now()
        );

        assertTrue(firstOutcome.solved());

        MissionRuleEngine.AttemptOutcome secondOutcome = ruleEngine.evaluateAttempt(
                session,
                stage2,
                puzzles,
                new PuzzleAttemptContext(1L, "FRANCE", null, null),
                LocalDateTime.now()
        );

        assertTrue(secondOutcome.solved());
    }

    @Test
    void shouldNotUnlockStage2AfterIncorrectStage1Answer() {
        MissionRuleEngine.AttemptOutcome outcome = ruleEngine.evaluateAttempt(
                session,
                stage1,
                puzzles,
                new PuzzleAttemptContext(1L, "WRONG", null, null),
                LocalDateTime.now()
        );

        assertFalse(outcome.solved());

        assertThrows(
                MissionRuleEngine.PuzzleLockedException.class,
                () -> ruleEngine.evaluateAttempt(
                        session,
                        stage2,
                        puzzles,
                        new PuzzleAttemptContext(1L, "FRANCE", null, null),
                        LocalDateTime.now()
                )
        );
    }

    @Test
    void shouldKeepStage3LockedUntilStage2IsSolved() {

        System.out.println("Unlocked evidence: " + session.getUnlockedEvidence());
        System.out.println("Stage 3 required clues: " + stage3.getRequiredClues());
        System.out.println("Unlocked puzzle IDs: " + session.getUnlockedPuzzleIds());
        ruleEngine.evaluateAttempt(
                session,
                stage1,
                puzzles,
                new PuzzleAttemptContext(1L, "1865", null, null),
                LocalDateTime.now()
        );

        assertThrows(
                MissionRuleEngine.PuzzleLockedException.class,
                () -> ruleEngine.evaluateAttempt(
                        session,
                        stage3,
                        puzzles,
                        new PuzzleAttemptContext(1L, "1851", null, null),
                        LocalDateTime.now()
                )
        );

        ruleEngine.evaluateAttempt(
                session,
                stage2,
                puzzles,
                new PuzzleAttemptContext(1L, "FRANCE", null, null),
                LocalDateTime.now()
        );

        MissionRuleEngine.AttemptOutcome thirdOutcome = ruleEngine.evaluateAttempt(
                session,
                stage3,
                puzzles,
                new PuzzleAttemptContext(1L, "1851", null, null),
                LocalDateTime.now()
        );

        assertTrue(thirdOutcome.solved());
    }
}


