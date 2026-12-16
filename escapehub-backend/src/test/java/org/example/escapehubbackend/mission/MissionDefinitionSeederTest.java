package org.example.escapehubbackend.mission;

import org.example.escapehubbackend.engine.MissionRuleEngine;
import org.example.escapehubbackend.engine.PuzzleAttemptContext;
import org.example.escapehubbackend.model.Mission;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.repository.MissionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("h2")
@Transactional
class MissionDefinitionSeederTest {

    @Autowired
    private MissionDefinitionLoader definitionLoader;

    @Autowired
    private MissionDefinitionSeeder seeder;

    @Autowired
    private MissionRepository missionRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Test
    void seedsEncryptedLibraryMissionAndPuzzlesIdempotently() {
        String expectedTitle = definitionLoader.findByCode("encrypted-library")
                .orElseThrow()
                .title();

        seeder.seedAll();
        seeder.seedAll();

        List<Mission> seededMissions = missionRepository.findAll().stream()
                .filter(m -> expectedTitle.equals(m.getTitle()))
                .toList();

        assertThat(seededMissions).hasSize(1);

        List<Puzzle> puzzles = puzzleRepository.findByMissionId(seededMissions.get(0).getId());
        assertThat(puzzles).extracting(Puzzle::getCode)
                .containsExactlyInAnyOrder("puzzle-a", "puzzle-b", "puzzle-c", "puzzle-d");

        Puzzle finalPuzzle = puzzles.stream()
                .filter(p -> "puzzle-d".equals(p.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(finalPuzzle.isFinalStage()).isTrue();
        assertThat(finalPuzzle.getRequiredClues())
                .containsExactlyInAnyOrder("evidence-5", "evidence-6", "evidence-7");
    }

    @Test
    void seededMissionRunsEndToEndThroughMissionRuleEngine() {
        String expectedTitle = definitionLoader.findByCode("encrypted-library")
                .orElseThrow()
                .title();

        seeder.seedAll();

        Mission mission = missionRepository.findAll().stream()
                .filter(m -> expectedTitle.equals(m.getTitle()))
                .findFirst()
                .orElseThrow();

        List<Puzzle> allPuzzles = puzzleRepository.findByMissionId(mission.getId());
        Map<String, Puzzle> byCode = allPuzzles.stream()
                .collect(Collectors.toMap(Puzzle::getCode, Function.identity()));

        MissionSession session = new MissionSession(10L, mission.getId());
        MissionRuleEngine ruleEngine = new MissionRuleEngine();
        LocalDateTime now = LocalDateTime.now();

        // 1. Anti-bypass: το τελικό στάδιο είναι κλειδωμένο πριν λυθούν οι 3 διαδρομές
        assertThatThrownBy(() -> ruleEngine.evaluateAttempt(
                session,
                byCode.get("puzzle-d"),
                allPuzzles,
                new PuzzleAttemptContext(1L, "NANTES-73", null, null),
                now
        )).isInstanceOf(MissionRuleEngine.PuzzleLockedException.class);

        // 2. Μη γραμμική επίλυση (C -> A -> B)
        var outcomeC = ruleEngine.evaluateAttempt(
                session, byCode.get("puzzle-c"), allPuzzles,
                new PuzzleAttemptContext(1L, "Nantes", null, null), now);
        assertThat(outcomeC.solved()).isTrue();
        assertThat(outcomeC.revealedClue()).isEqualTo("evidence-7");

        var outcomeA = ruleEngine.evaluateAttempt(
                session, byCode.get("puzzle-a"), allPuzzles,
                new PuzzleAttemptContext(1L, null, null, Map.of("puzzle-a", "1870")), now);
        assertThat(outcomeA.solved()).isTrue();
        assertThat(outcomeA.revealedClue()).isEqualTo("evidence-5");

        var outcomeB = ruleEngine.evaluateAttempt(
                session, byCode.get("puzzle-b"), allPuzzles,
                new PuzzleAttemptContext(2L, "1797", null, null), now);
        assertThat(outcomeB.solved()).isTrue();
        assertThat(outcomeB.newlyUnlockedPuzzles()).extracting(Puzzle::getCode).contains("puzzle-d");

        // 3. Τελικό χρηματοκιβώτιο σε Co-op (2 παίκτες): ο 1ος καταγράφει επιβεβαίωση 1/2, ο 2ος το ανοίγει
        var firstFinalAttempt = ruleEngine.evaluateAttempt(
                session, byCode.get("puzzle-d"), allPuzzles,
                new PuzzleAttemptContext(1L, "nantes-73", null, null, 2), now);
        assertThat(firstFinalAttempt.solved()).isFalse();
        assertThat(firstFinalAttempt.missionCompleted()).isFalse();

        var secondFinalAttempt = ruleEngine.evaluateAttempt(
                session, byCode.get("puzzle-d"), allPuzzles,
                new PuzzleAttemptContext(2L, "NANTES-73", null, null, 2), now);
        assertThat(secondFinalAttempt.solved()).isTrue();
        assertThat(secondFinalAttempt.missionCompleted()).isTrue();

        // 4. Τελικό χρηματοκιβώτιο σε Solo (1 παίκτης): ολοκληρώνεται με 1 επιβεβαίωση
        MissionSession soloSession = new MissionSession(11L, mission.getId());
        ruleEngine.evaluateAttempt(soloSession, byCode.get("puzzle-a"), allPuzzles, new PuzzleAttemptContext(1L, "1870", null, null, 1), now);
        ruleEngine.evaluateAttempt(soloSession, byCode.get("puzzle-b"), allPuzzles, new PuzzleAttemptContext(1L, "1797", null, null, 1), now);
        ruleEngine.evaluateAttempt(soloSession, byCode.get("puzzle-c"), allPuzzles, new PuzzleAttemptContext(1L, "Nantes", null, null, 1), now);

        var soloFinal = ruleEngine.evaluateAttempt(
                soloSession, byCode.get("puzzle-d"), allPuzzles,
                new PuzzleAttemptContext(1L, "nantes-73", null, null, 1), now);
        assertThat(soloFinal.solved()).isTrue();
        assertThat(soloFinal.missionCompleted()).isTrue();
    }

    @Test
    void seedsMission2IdempotentlyWithoutDuplicatingExistingMissions() {
        String mission1Title = definitionLoader.findByCode("encrypted-library")
                .orElseThrow()
                .title();
        String mission2Title = definitionLoader.findByCode("verne-cipher-vault")
                .orElseThrow()
                .title();

        // Εκτέλεση πολλές φορές πάνω στην ίδια βάση
        seeder.seedAll();
        seeder.seedAll();
        seeder.seedAll();

        List<Mission> mission1Matches = missionRepository.findAll().stream()
                .filter(m -> mission1Title.equals(m.getTitle()))
                .toList();
        List<Mission> mission2Matches = missionRepository.findAll().stream()
                .filter(m -> mission2Title.equals(m.getTitle()))
                .toList();

        assertThat(mission1Matches).hasSize(1);
        assertThat(mission2Matches).hasSize(1);

        List<Puzzle> m2Puzzles = puzzleRepository.findByMissionId(mission2Matches.get(0).getId());
        assertThat(m2Puzzles).extracting(Puzzle::getCode)
                .containsExactlyInAnyOrder("m2-puzzle-1", "m2-puzzle-2", "m2-puzzle-3", "m2-puzzle-4");

        Puzzle finalPuzzle = m2Puzzles.stream()
                .filter(p -> "m2-puzzle-4".equals(p.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(finalPuzzle.isFinalStage()).isTrue();
        assertThat(finalPuzzle.getRequiredClues())
                .containsExactlyInAnyOrder("m2-evidence-3", "m2-evidence-4", "m2-evidence-5");
    }

    @Test
    void mission2HandlesSequentialDependenciesInputNormalizationAndCoop() {
        String mission2Title = definitionLoader.findByCode("verne-cipher-vault")
                .orElseThrow()
                .title();

        seeder.seedAll();

        Mission mission2 = missionRepository.findAll().stream()
                .filter(m -> mission2Title.equals(m.getTitle()))
                .findFirst()
                .orElseThrow();

        List<Puzzle> allPuzzles = puzzleRepository.findByMissionId(mission2.getId());
        Map<String, Puzzle> byCode = allPuzzles.stream()
                .collect(Collectors.toMap(Puzzle::getCode, Function.identity()));

        MissionSession session = new MissionSession(20L, mission2.getId());
        MissionRuleEngine ruleEngine = new MissionRuleEngine();
        LocalDateTime now = LocalDateTime.now();

        // 1. Anti-bypass: το Στάδιο 2 είναι κλειδωμένο πριν λυθεί το Στάδιο 1
        assertThatThrownBy(() -> ruleEngine.evaluateAttempt(
                session,
                byCode.get("m2-puzzle-2"),
                allPuzzles,
                new PuzzleAttemptContext(1L, "France", null, null, 2),
                now
        )).isInstanceOf(MissionRuleEngine.PuzzleLockedException.class);

        // 2. Στάδιο 1 με κενά γύρω από τον αριθμό (input normalization)
        var step1 = ruleEngine.evaluateAttempt(
                session, byCode.get("m2-puzzle-1"), allPuzzles,
                new PuzzleAttemptContext(1L, "   1865   ", null, null, 2), now);
        assertThat(step1.solved()).isTrue();
        assertThat(step1.revealedClue()).isEqualTo("m2-evidence-3");

        // 3. Στάδιο 2 με μικτά πεζά/κεφαλαία και κενά (input normalization)
        var step2 = ruleEngine.evaluateAttempt(
                session, byCode.get("m2-puzzle-2"), allPuzzles,
                new PuzzleAttemptContext(2L, "  fRaNcE  ", null, null, 2), now);
        assertThat(step2.solved()).isTrue();
        assertThat(step2.revealedClue()).isEqualTo("m2-evidence-4");

        // 4. Στάδιο 3 με κενά
        var step3 = ruleEngine.evaluateAttempt(
                session, byCode.get("m2-puzzle-3"), allPuzzles,
                new PuzzleAttemptContext(1L, " 1851 ", null, null, 2), now);
        assertThat(step3.solved()).isTrue();
        assertThat(step3.revealedClue()).isEqualTo("m2-evidence-5");

        // 5. Στάδιο 4 (Ασύμμετρο συνεργατικό κλείδωμα): απαιτεί 2 παίκτες & δέχεται πεζά + κενά
        var coopFirst = ruleEngine.evaluateAttempt(
                session, byCode.get("m2-puzzle-4"), allPuzzles,
                new PuzzleAttemptContext(1L, "  france-3716  ", null, null, 2), now);
        assertThat(coopFirst.solved()).isFalse();
        assertThat(coopFirst.missionCompleted()).isFalse();

        var coopSecond = ruleEngine.evaluateAttempt(
                session, byCode.get("m2-puzzle-4"), allPuzzles,
                new PuzzleAttemptContext(2L, "FRANCE-3716", null, null, 2), now);
        assertThat(coopSecond.solved()).isTrue();
        assertThat(coopSecond.missionCompleted()).isTrue();
    }
}