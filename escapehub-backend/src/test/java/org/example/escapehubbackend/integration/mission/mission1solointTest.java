package org.example.escapehubbackend.integration.mission;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.example.escapehubbackend.model.Team;
import org.example.escapehubbackend.model.User;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.example.escapehubbackend.repository.TeamRepository;
import org.example.escapehubbackend.repository.UserRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional


class mission2intTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private UserRepository userRepository;

    private MissionSession createSession(Long missionId) {
        MissionSession session = new MissionSession(1L, missionId);
        return sessionRepository.saveAndFlush(session);
    }

    private MissionSession createCoopSession(Long missionId) {
        User p1 = new User();
        p1.setUsername("coop_test_p1_" + missionId);
        p1.setEmail("coop_test_p1_" + missionId + "@escapehub.test");
        p1.setPassword("Test123!");
        p1 = userRepository.saveAndFlush(p1);

        User p2 = new User();
        p2.setUsername("coop_test_p2_" + missionId);
        p2.setEmail("coop_test_p2_" + missionId + "@escapehub.test");
        p2.setPassword("Test123!");
        p2 = userRepository.saveAndFlush(p2);

        Team team = new Team("coop-test-team-" + missionId, p1.getId());
        team.getMembers().add(p1);
        team.getMembers().add(p2);
        team = teamRepository.saveAndFlush(team);

        MissionSession session = new MissionSession(team.getId(), missionId);
        return sessionRepository.saveAndFlush(session);
    }

    private Puzzle createPuzzle(
            Long missionId,
            String code,
            PuzzleType type,
            String answer,
            String reward,
            boolean finalStage,
            java.util.List<String> requiredClues
    ) {
        Puzzle puzzle = new Puzzle(
                missionId,
                code,
                type,
                answer,
                reward,
                finalStage,
                requiredClues
        );

        return puzzleRepository.saveAndFlush(puzzle);
    }

    private void submitAttempt(
            Long sessionId,
            Long puzzleId,
            String requestBody
    ) throws Exception {

        mockMvc.perform(post(
                "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                sessionId,
                puzzleId
        )
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody));
    }

    // TEST 1:
    // A locked puzzle should return 403 Forbidden.

    @Test
    void shouldRejectLockedPuzzle() throws Exception {

        Long missionId = 2001L;

        MissionSession session = createSession(missionId);

        Puzzle puzzle1 = createPuzzle(
                missionId,
                "m2-puzzle-1",
                PuzzleType.EXTERNAL_API,
                "1865",
                "clue-1",
                false,
                java.util.List.of()
        );

        Puzzle puzzle2 = createPuzzle(
                missionId,
                "m2-puzzle-2",
                PuzzleType.EXTERNAL_API,
                "France",
                "clue-2",
                false,
                java.util.List.of("clue-1")
        );

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle2.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "userId": 1,
                        "answer": "France"
                    }
                    """))
                .andExpect(status().isForbidden());
    }

    // TEST 2:
    // Correct answer should solve Stage 1 and unlock Stage 2.

    @Test
    void shouldSolveStage1AndUnlockStage2() throws Exception {
        Long missionId = 2002L;

        MissionSession session = createSession(missionId);

        Puzzle puzzle1 = createPuzzle(
                missionId,
                "m2-puzzle-1",
                PuzzleType.EXTERNAL_API,
                "1865",
                "clue-1",
                false,
                java.util.List.of()
        );

        Puzzle puzzle2 = createPuzzle(
                missionId,
                "m2-puzzle-2",
                PuzzleType.EXTERNAL_API,
                "France",
                "clue-2",
                false,
                java.util.List.of("clue-1")
        );

        // Solve Stage 1
        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle1.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {
                    "userId": 1,
                    "answer": "1865"
                }
                """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":true")
                ));

        // Verify that Stage 2 is now unlocked by attempting it.
        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle2.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {
                    "userId": 1,
                    "answer": "France"
                }
                """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":true")
                ));
    }

    // TEST 3:
    // Incorrect answer should not solve the puzzle.

    @Test
    void shouldRejectIncorrectAnswer() throws Exception {

        Long missionId = 2003L;

        MissionSession session = createSession(missionId);

        Puzzle puzzle = createPuzzle(
                missionId,
                "m2-puzzle-1",
                PuzzleType.EXTERNAL_API,
                "1865",
                "clue-1",
                false,
                java.util.List.of()
        );

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "userId": 1,
                        "answer": "1900"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":false")
                ));
    }

    // TEST 4:
    // Solving an already solved puzzle should return alreadySolved=true.

    @Test
    void shouldRecognizeAlreadySolvedPuzzle() throws Exception {

        Long missionId = 2004L;

        MissionSession session = createSession(missionId);

        Puzzle puzzle = createPuzzle(
                missionId,
                "m2-puzzle-1",
                PuzzleType.EXTERNAL_API,
                "1865",
                null,
                false,
                java.util.List.of()
        );

        String request = """
                {
                    "userId": 1,
                    "answer": "1865"
                }
                """;

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":true")
                ));

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        puzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"alreadySolved\":true")
                ));
    }

    // TEST 5:
    // Collaborative puzzle requires two different contributors.

    @Test
    void shouldRequireTwoDifferentPlayersForCollaborativePuzzle()
            throws Exception {

        Long missionId = 2005L;

        MissionSession session = createCoopSession(missionId);

        Puzzle finalPuzzle = createPuzzle(
                missionId,
                "m2-puzzle-4",
                PuzzleType.COLLABORATIVE,
                "FRANCE-3716",
                null,
                true,
                java.util.List.of()
        );

        // First player: correct answer, but puzzle is not solved yet.

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        finalPuzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "userId": 1,
                        "answer": "FRANCE-3716"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":false")
                ));

        // Same player again: still only one distinct contributor.

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        finalPuzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "userId": 1,
                        "answer": "FRANCE-3716"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":false")
                ));

        // Second player: now the puzzle should be solved.

        mockMvc.perform(post(
                        "/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt",
                        session.getId(),
                        finalPuzzle.getId()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "userId": 2,
                        "answer": "FRANCE-3716"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("\"solved\":true")
                ))
                .andExpect(content().string(
                        containsString("\"missionComplete\":true")
                ));
    }
}