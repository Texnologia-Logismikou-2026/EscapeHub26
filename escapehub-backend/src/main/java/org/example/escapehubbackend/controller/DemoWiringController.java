package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.mission.MissionDefinition;
import org.example.escapehubbackend.mission.MissionDefinitionLoader;
import org.example.escapehubbackend.model.Mission;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;
import org.example.escapehubbackend.model.Team;
import org.example.escapehubbackend.model.User;
import org.example.escapehubbackend.repository.MissionRepository;
import org.example.escapehubbackend.repository.PuzzleRepository;
import org.example.escapehubbackend.repository.TeamRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class DemoWiringController {

    private final MissionRepository missionRepository;
    private final PuzzleRepository puzzleRepository;
    private final TeamRepository teamRepository;
    private final MissionDefinitionLoader definitionLoader;

    public DemoWiringController(
            MissionRepository missionRepository,
            PuzzleRepository puzzleRepository,
            TeamRepository teamRepository,
            MissionDefinitionLoader definitionLoader
    ) {
        this.missionRepository = missionRepository;
        this.puzzleRepository = puzzleRepository;
        this.teamRepository = teamRepository;
        this.definitionLoader = definitionLoader;
    }

    @GetMapping("/test")
    public Map<String, String> test() {
        return Map.of(
                "message", "Backend connected (Spring Boot + PostgreSQL)",
                "version", "0.3.0",
                "branch", "main"
        );
    }

    @GetMapping("/search")
    public Map<String, String> search(@RequestParam String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return Map.of("message", "Please enter a search term.");
        }

        List<String> hits = new ArrayList<>();

        for (Mission m : missionRepository.findAll()) {
            if ((m.getTitle() != null && m.getTitle().toLowerCase(Locale.ROOT).contains(q))
                    || (m.getDescription() != null && m.getDescription().toLowerCase(Locale.ROOT).contains(q))) {
                hits.add("Mission: " + m.getTitle());
            }
        }

        for (MissionDefinition def : definitionLoader.findAll()) {
            if (def.evidence() != null) {
                for (MissionDefinition.EvidenceDefinition ev : def.evidence()) {
                    if (ev.unlockedByDefault() && (
                            (ev.title() != null && ev.title().toLowerCase(Locale.ROOT).contains(q))
                                    || (ev.content() != null && ev.content().toLowerCase(Locale.ROOT).contains(q)))) {
                        hits.add(ev.title() + " — " + ev.content());
                    }
                }
            }
        }

        if (hits.isEmpty()) {
            return Map.of("message", "No results found for \"" + query + "\".");
        }
        return Map.of("message", String.join(" | ", hits));
    }

    @GetMapping("/missions/{missionId}/puzzles")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getMissionPuzzles(
            @PathVariable Long missionId,
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) Long userId
    ) {
        Optional<Mission> missionOpt = missionRepository.findById(missionId);
        if (missionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Mission mission = missionOpt.get();

        MissionDefinition definition = definitionLoader.findAll().stream()
                .filter(d -> d.title() != null && d.title().equals(mission.getTitle()))
                .findFirst()
                .orElse(null);

        Map<String, MissionDefinition.PuzzleDefinition> defByCode = new HashMap<>();
        Map<String, MissionDefinition.EvidenceDefinition> evidenceById = new HashMap<>();

        if (definition != null) {
            if (definition.puzzles() != null) {
                for (MissionDefinition.PuzzleDefinition p : definition.puzzles()) {
                    defByCode.put(p.id(), p);
                }
            }
            if (definition.evidence() != null) {
                for (MissionDefinition.EvidenceDefinition ev : definition.evidence()) {
                    evidenceById.put(ev.id(), ev);
                }
            }
        }

        List<Puzzle> puzzles = puzzleRepository.findByMissionId(missionId).stream()
                .sorted(Comparator.comparing(Puzzle::getId))
                .toList();

        RoleBriefing role = resolveRoleBriefing(definition, puzzles, teamId, userId);

        Map<String, String> evidenceMap = evidenceById.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().title() + ": " + e.getValue().content()
                ));

        List<Object> result = new ArrayList<>();
        for (Puzzle puzzle : puzzles) {
            MissionDefinition.PuzzleDefinition pDef = defByCode.get(puzzle.getCode());

            List<String> clues = new ArrayList<>();
            boolean hasHiddenCoopClue = false;
            if (pDef != null && pDef.requiredEvidenceIds() != null) {
                for (String evId : pDef.requiredEvidenceIds()) {
                    MissionDefinition.EvidenceDefinition ev = evidenceById.get(evId);
                    if (ev != null && ev.unlockedByDefault()) {
                        if (role.visibleEvidenceIds() == null || role.visibleEvidenceIds().contains(evId)) {
                            clues.add(ev.title() + ": " + ev.content());
                        } else {
                            hasHiddenCoopClue = true;
                        }
                    }
                }
            }
            if (hasHiddenCoopClue) {
                clues.add("[Co-op] Το αρχικό στοιχείο αυτού του σταδίου το κατέχει συμπαίκτης με άλλο ρόλο. Ζήτησέ του να το μοιραστεί στο Shared Diary!");
            }
            if (clues.isEmpty()) {
                clues.add("Έλεγξε τα ξεκλειδωμένα στοιχεία από προηγούμενα στάδια και το Shared Diary της ομάδας σου.");
            }

            int requiredContributors = puzzle.getType() == PuzzleType.COLLABORATIVE && role.teamSize() >= 2 ? 2 : 1;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", puzzle.getId());
            item.put("code", puzzle.getCode());
            item.put("type", puzzle.getType().name());
            item.put("title", pDef != null && pDef.title() != null ? pDef.title() : puzzle.getCode());
            item.put("prompt", pDef != null && pDef.prompt() != null ? pDef.prompt() : "Enter the answer for " + puzzle.getCode());
            item.put("clues", clues);
            item.put("requiredClues", puzzle.getRequiredClues() != null ? puzzle.getRequiredClues() : List.of());
            item.put("clueReward", puzzle.getClueReward());
            item.put("rewardEvidenceId", puzzle.getClueReward());
            item.put("hintsCount", puzzle.getEffectiveHints().size());
            item.put("finalStage", puzzle.isFinalStage());
            item.put("evidenceMap", evidenceMap);
            item.put("mode", role.mode());
            item.put("teamSize", role.teamSize());
            item.put("playerRole", role.roleName());
            item.put("playerRoleDescription", role.roleDescription());
            item.put("recommendedForRole", role.recommendedPuzzles().contains(puzzle.getCode()));
            item.put("requiredContributors", requiredContributors);
            result.add(item);
        }

        return ResponseEntity.ok(result);
    }

    private RoleBriefing resolveRoleBriefing(
            MissionDefinition definition,
            List<Puzzle> puzzles,
            Long teamId,
            Long userId
    ) {
        Set<String> allPuzzleCodes = puzzles.stream().map(Puzzle::getCode).collect(Collectors.toSet());
        if (teamId == null) {
            return RoleBriefing.solo(1, allPuzzleCodes);
        }
        Optional<Team> teamOpt = teamRepository.findById(teamId);
        if (teamOpt.isEmpty()) {
            return RoleBriefing.solo(1, allPuzzleCodes);
        }
        List<Long> memberIds = teamOpt.get().getMembers().stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .sorted()
                .toList();

        int teamSize = Math.max(1, memberIds.size());
        if (teamSize < 2 || userId == null) {
            return RoleBriefing.solo(teamSize, allPuzzleCodes);
        }

        int idx = memberIds.indexOf(userId);
        if (idx < 0) {
            idx = 0;
        }

        // Mission 2: Verne Cipher Vault (asymmetric Player A / Player B roles)
        if (definition != null && "verne-cipher-vault".equals(definition.code())) {
            if (idx % 2 == 0) {
                return new RoleBriefing(
                        "COOP", teamSize,
                        "Βιβλιοθηκονόμος (Player A)",
                        "Κατέχεις τον Αρχικό Φάκελο (Στάδιο 1). Ερεύνησε Open Library & Wikidata στα Στάδια 1–3, μοιράσου τα έτη και τη χώρα στο Shared Diary και συντονίσου με τον Αναλυτή για το τελικό κλείδωμα.",
                        Set.of("m2-evidence-1"),
                        Set.of("m2-puzzle-1", "m2-puzzle-2", "m2-puzzle-3", "m2-puzzle-4")
                );
            }
            return new RoleBriefing(
                    "COOP", teamSize,
                    "Κρυπτοαναλυτής (Player B)",
                    "Κατέχεις το Κρυπτογραφημένο Σημείωμα με τον κανόνα του τελικού κλειδώματος (ΧΩΡΑ-ΑΘΡΟΙΣΜΑ). Καθοδήγησε τον Βιβλιοθηκονόμο στο Shared Diary και υπέβαλε το συμπληρωματικό σου μέρος ή τον τελικό κωδικό.",
                    Set.of("m2-evidence-2"),
                    Set.of("m2-puzzle-4")
            );
        }

        // Mission 1: Encrypted Library
        if (definition == null || "encrypted-library".equals(definition.code())) {
            if (teamSize == 2) {
                if (idx % 2 == 0) {
                    return new RoleBriefing(
                            "COOP", teamSize,
                            "Αρχειονόμος Βιβλιοθήκης",
                            "Κατέχεις τα αρχικά στοιχεία Open Library (Διαδρομές Α & Β). Μοιράσου τα ευρήματά σου στο Shared Diary και ζήτα τον κανόνα συνδυασμού από τον Ερευνητή.",
                            Set.of("evidence-2", "evidence-3"),
                            Set.of("puzzle-a", "puzzle-b", "puzzle-d")
                    );
                }
                return new RoleBriefing(
                        "COOP", teamSize,
                        "Ιστορικός Ερευνητής",
                        "Κατέχεις το Wikidata στοιχείο (Διαδρομή Γ) και το Ημερολόγιο με τον κανόνα του χρηματοκιβωτίου. Συντονίσου με τον Αρχειονόμο μέσω του Shared Diary.",
                        Set.of("evidence-1", "evidence-4"),
                        Set.of("puzzle-c", "puzzle-d")
                );
            }

            int slot = idx % 3;
            if (slot == 0) {
                return new RoleBriefing(
                        "COOP", teamSize,
                        "Αρχειονόμος Βιβλιοθήκης",
                        "Κατέχεις τα βιβλιογραφικά στοιχεία Open Library (Διαδρομές Α & Β). Μοιράσου τα στο Shared Diary.",
                        Set.of("evidence-2", "evidence-3"),
                        Set.of("puzzle-a", "puzzle-b", "puzzle-d")
                );
            }
            if (slot == 1) {
                return new RoleBriefing(
                        "COOP", teamSize,
                        "Ιστορικός Ερευνητής",
                        "Κατέχεις τη Σφραγίδα Ταχυδρομείου Wikidata (Διαδρομή Γ). Συνεργάσου με την ομάδα στο Shared Diary.",
                        Set.of("evidence-4"),
                        Set.of("puzzle-c", "puzzle-d")
                );
            }
            return new RoleBriefing(
                    "COOP", teamSize,
                    "Κρυπτογράφος",
                    "Κατέχεις το Ημερολόγιο Γραφείου με τον τελικό κανόνα του χρηματοκιβωτίου. Καθοδήγησε την ομάδα για τον συνδυασμό των κλειδιών.",
                    Set.of("evidence-1", "evidence-2"),
                    Set.of("puzzle-d")
            );
        }

        // Generic fallback for any additional mission definitions
        List<String> defaultEvIds = definition.evidence() == null ? List.of() : definition.evidence().stream()
                .filter(MissionDefinition.EvidenceDefinition::unlockedByDefault)
                .map(MissionDefinition.EvidenceDefinition::id)
                .toList();
        Set<String> assignedEvidence = new HashSet<>();
        for (int i = 0; i < defaultEvIds.size(); i++) {
            if (i % 2 == idx % 2) {
                assignedEvidence.add(defaultEvIds.get(i));
            }
        }
        return new RoleBriefing(
                "COOP", teamSize,
                idx % 2 == 0 ? "Ερευνητής Πεδίου (Role A)" : "Αναλυτής Αρχείων (Role B)",
                "Μοιραστείτε τα αρχικά σας στοιχεία στο Shared Diary για να λύσετε τη σειρά των γρίφων.",
                assignedEvidence.isEmpty() ? null : assignedEvidence,
                allPuzzleCodes
        );
    }

    private record RoleBriefing(
            String mode,
            int teamSize,
            String roleName,
            String roleDescription,
            Set<String> visibleEvidenceIds,
            Set<String> recommendedPuzzles
    ) {
        static RoleBriefing solo(int teamSize, Set<String> allPuzzles) {
            return new RoleBriefing(
                    "SOLO",
                    teamSize,
                    "Ανεξάρτητος Ερευνητής (Solo)",
                    "Παίζεις μόνος — έχεις πρόσβαση σε όλα τα αρχικά στοιχεία και ανοίγεις το χρηματοκιβώτιο με μία επιβεβαίωση.",
                    null,
                    allPuzzles
            );
        }
    }
}