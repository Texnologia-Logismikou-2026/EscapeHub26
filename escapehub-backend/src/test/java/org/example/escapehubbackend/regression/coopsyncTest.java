package org.example.escapehubbackend.regression;

import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.engine.CollaborativePuzzleValidator;
import org.example.escapehubbackend.engine.PuzzleAttemptContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class coopsyncTest {
    private CollaborativePuzzleValidator validator;
    private MissionSession session;
    private Puzzle puzzle;

    @BeforeEach
    void setUp() {
        validator = new CollaborativePuzzleValidator();

        session = new MissionSession(1L, 1L);

        puzzle = new Puzzle(
                1L,
                "test-coop-puzzle",
                PuzzleType.COLLABORATIVE,
                "FRANCE-3716",
                null,
                true
        );
    }

    @Test
    void shouldNotSolveWithOnlyOneContributor() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, "FRANCE-3716", null, null
        );

        assertFalse(validator.validate(puzzle, session, context));
    }

    @Test
    void shouldNotCountSameUserTwice() {
        PuzzleAttemptContext firstAttempt = new PuzzleAttemptContext(
                1L, "FRANCE-3716", null, null
        );

        PuzzleAttemptContext secondAttempt = new PuzzleAttemptContext(
                1L, "FRANCE-3716", null, null
        );

        assertFalse(validator.validate(puzzle, session, firstAttempt));
        assertFalse(validator.validate(puzzle, session, secondAttempt));
    }

    @Test
    void shouldSolveWithTwoDifferentContributors() {
        PuzzleAttemptContext firstAttempt = new PuzzleAttemptContext(
                1L, "FRANCE-3716", null, null
        );

        PuzzleAttemptContext secondAttempt = new PuzzleAttemptContext(
                2L, "FRANCE-3716", null, null
        );

        assertFalse(validator.validate(puzzle, session, firstAttempt));
        assertTrue(validator.validate(puzzle, session, secondAttempt));
    }

    @Test
    void shouldRejectIncorrectAnswer() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, "WRONG-ANSWER", null, null
        );

        assertFalse(validator.validate(puzzle, session, context));
    }
}
