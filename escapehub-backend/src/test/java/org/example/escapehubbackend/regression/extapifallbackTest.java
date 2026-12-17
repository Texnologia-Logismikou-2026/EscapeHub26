package org.example.escapehubbackend.regression;


import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.engine.ExternalApiPuzzleValidator;
import org.example.escapehubbackend.engine.PuzzleAttemptContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class extapifallbackTest {

    private ExternalApiPuzzleValidator validator;
    private Puzzle puzzle;
    private MissionSession session;

    @BeforeEach
    void setUp() {
        validator = new ExternalApiPuzzleValidator();

        puzzle = new Puzzle(
                1L,
                "test-api-puzzle",
                PuzzleType.EXTERNAL_API,
                "1865",
                "test-clue",
                false
        );

        session = new MissionSession(1L, 1L);
    }

    @Test
    void shouldAcceptCorrectApiSnapshot() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, null, null,
                Map.of("test-api-puzzle", "1865")
        );

        assertTrue(validator.validate(puzzle, session, context));
    }

    @Test
    void shouldRejectIncorrectApiSnapshot() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, null, null,
                Map.of("test-api-puzzle", "1900")
        );

        assertFalse(validator.validate(puzzle, session, context));
    }

    @Test
    void shouldFallbackToManualAnswerWhenSnapshotIsMissing() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, "1865", null, Map.of()
        );

        assertTrue(validator.validate(puzzle, session, context));
    }

    @Test
    void shouldRejectIncorrectManualAnswer() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, "1900", null, Map.of()
        );

        assertFalse(validator.validate(puzzle, session, context));
    }

    @Test
    void shouldNotFallbackWhenSnapshotExistsButIsIncorrect() {
        PuzzleAttemptContext context = new PuzzleAttemptContext(
                1L, "1865", null,
                Map.of("test-api-puzzle", "1900")
        );

        assertFalse(validator.validate(puzzle, session, context));
    }
}
