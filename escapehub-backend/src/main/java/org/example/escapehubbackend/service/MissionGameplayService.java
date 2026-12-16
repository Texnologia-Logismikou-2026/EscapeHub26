package org.example.escapehubbackend.service;

import org.example.escapehubbackend.dto.HintRequest;
import org.example.escapehubbackend.dto.HintResponse;
import org.example.escapehubbackend.dto.PuzzleAttemptRequest;
import org.example.escapehubbackend.dto.PuzzleAttemptResponse;
import org.example.escapehubbackend.engine.MissionRuleEngine;
import org.example.escapehubbackend.engine.MissionRuleEngine.AttemptOutcome;
import org.example.escapehubbackend.engine.PuzzleAttemptContext;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MissionGameplayService {

    private static final long HINT_PENALTY_SECONDS = 30L;
    private static final int HINT_SCORE_PENALTY = 50;

    private final MissionSessionRepository sessionRepository;
    private final PuzzleRepository puzzleRepository;
    private final DiaryEntryRepository diaryEntryRepository;
    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final MissionRuleEngine ruleEngine;

    public MissionGameplayService(
            MissionSessionRepository sessionRepository,
            PuzzleRepository puzzleRepository,
            DiaryEntryRepository diaryEntryRepository,
            UserRepository userRepository,
            TeamRepository teamRepository
    ) {
        this.sessionRepository = sessionRepository;
        this.puzzleRepository = puzzleRepository;
        this.diaryEntryRepository = diaryEntryRepository;
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.ruleEngine = new MissionRuleEngine();
    }

    @Transactional
    public HintResponse requestHint(Long sessionId, Long stageId, HintRequest request) {
        MissionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("MissionSession not found: " + sessionId));

        if (session.isAbandoned()) {
            throw new IllegalStateException("Mission session " + sessionId + " has been abandoned.");
        }

        Puzzle targetPuzzle = puzzleRepository.findById(stageId)
                .orElseThrow(() -> new IllegalArgumentException("Puzzle/stage not found: " + stageId));

        if (!targetPuzzle.getMissionId().equals(session.getMissionId())) {
            throw new IllegalArgumentException("Stage does not belong to the active mission");
        }

        List<String> availableHints = targetPuzzle.getEffectiveHints();
        String keyPrefix = (targetPuzzle.getId() != null ? targetPuzzle.getId() : targetPuzzle.getCode()) + ":";

        int nextIndex = -1;
        for (int i = 0; i < availableHints.size(); i++) {
            String hintKey = keyPrefix + i;
            if (!session.getUsedHints().contains(hintKey)) {
                nextIndex = i;
                break;
            }
        }

        HintResponse response = new HintResponse();
        response.setSessionId(session.getId());
        response.setPuzzleId(targetPuzzle.getId());
        response.setStageCode(targetPuzzle.getCode());
        response.setTotalHintPenaltySeconds(session.getHintPenaltySeconds());
        response.setTotalScorePenalty(session.getHintsUsed() * HINT_SCORE_PENALTY);

        if (nextIndex < 0) {
            response.setHint(null);
            response.setHintNumber(availableHints.size());
            response.setRemainingHints(0);
            response.setExhausted(true);
            response.setPenaltySecondsAdded(0L);
            response.setScorePenalty(0);
            response.setMessage("No more hints available for stage " + targetPuzzle.getCode() + ".");
            return response;
        }

        String selectedHint = availableHints.get(nextIndex);
        session.getUsedHints().add(keyPrefix + nextIndex);
        session.setHintsUsed(session.getHintsUsed() + 1);
        session.setHintPenaltySeconds(session.getHintPenaltySeconds() + HINT_PENALTY_SECONDS);

        String authorName = resolveHintAuthor(request);
        diaryEntryRepository.save(new DiaryEntry(
                session.getTeamId(),
                authorName,
                "[" + targetPuzzle.getCode() + "] Hint #" + (nextIndex + 1) + ": " + selectedHint + " (+" + HINT_PENALTY_SECONDS + "s penalty)"
        ));

        sessionRepository.save(session);

        int remaining = Math.max(0, availableHints.size() - (nextIndex + 1));
        response.setHint(selectedHint);
        response.setHintNumber(nextIndex + 1);
        response.setRemainingHints(remaining);
        response.setExhausted(remaining == 0);
        response.setPenaltySecondsAdded(HINT_PENALTY_SECONDS);
        response.setTotalHintPenaltySeconds(session.getHintPenaltySeconds());
        response.setScorePenalty(HINT_SCORE_PENALTY);
        response.setTotalScorePenalty(session.getHintsUsed() * HINT_SCORE_PENALTY);
        response.setMessage("Hint #" + (nextIndex + 1) + " unlocked for " + targetPuzzle.getCode() + " (+" + HINT_PENALTY_SECONDS + "s penalty).");
        return response;
    }

    @Transactional
    public PuzzleAttemptResponse submitAttempt(Long sessionId, Long puzzleId, PuzzleAttemptRequest request) {
        MissionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("MissionSession not found: " + sessionId));

        Puzzle targetPuzzle = puzzleRepository.findById(puzzleId)
                .orElseThrow(() -> new IllegalArgumentException("Puzzle not found: " + puzzleId));

        if (!targetPuzzle.getMissionId().equals(session.getMissionId())) {
            throw new IllegalArgumentException("Puzzle does not belong to the active mission");
        }

        List<Puzzle> allMissionPuzzles = puzzleRepository.findByMissionId(session.getMissionId());

        int teamSize = teamRepository.findById(session.getTeamId())
                .map(team -> team.getMembers() != null ? team.getMembers().size() : 1)
                .orElse(1);
        int requiredContributors = teamSize >= 2 ? 2 : 1;

        String collabPrefix = targetPuzzle.getId() + ":";
        long beforeContributors = countContributors(session, collabPrefix);

        PuzzleAttemptContext context = new PuzzleAttemptContext(
                request != null ? request.getUserId() : null,
                request != null ? request.getAnswer() : null,
                request != null ? request.getActionSequence() : null,
                request != null ? request.getExternalApiSnapshots() : null,
                requiredContributors
        );

        AttemptOutcome outcome = ruleEngine.evaluateAttempt(
                session,
                targetPuzzle,
                allMissionPuzzles,
                context,
                LocalDateTime.now()
        );

        long afterContributors = countContributors(session, collabPrefix);
        String authorName = resolveAuthorName(request != null ? request.getUserId() : null);
        String feedbackMessage = null;

        if (outcome.solved() && !outcome.alreadySolved()) {
            if (outcome.revealedClue() != null) {
                diaryEntryRepository.save(new DiaryEntry(
                        session.getTeamId(),
                        authorName,
                        "[" + targetPuzzle.getCode() + "] " + outcome.revealedClue()
                ));
            } else if (outcome.missionCompleted()) {
                diaryEntryRepository.save(new DiaryEntry(
                        session.getTeamId(),
                        authorName,
                        "[" + targetPuzzle.getCode() + "] Το χρηματοκιβώτιο άνοιξε! Η αποστολή ολοκληρώθηκε."
                ));
            }
        } else if (!outcome.solved()
                && targetPuzzle.getType() == PuzzleType.COLLABORATIVE
                && afterContributors > 0) {
            if (afterContributors > beforeContributors && afterContributors < requiredContributors) {
                diaryEntryRepository.save(new DiaryEntry(
                        session.getTeamId(),
                        authorName,
                        "[" + targetPuzzle.getCode() + "] Επιβεβαίωση κωδικού (" + afterContributors + "/"
                                + requiredContributors + "). Αναμονή επιβεβαίωσης από συμπαίκτη!"
                ));
                feedbackMessage = "Σωστή υποβολή! Επιβεβαίωση " + afterContributors + "/"
                        + requiredContributors + " — χρειάζεται επιβεβαίωση/συμπληρωματικό στοιχείο από συμπαίκτη.";
            } else if (afterContributors >= requiredContributors) {
                feedbackMessage = "Απαιτείται το συμπληρωματικό μέρος του κωδικού ή ο πλήρης κωδικός για να ολοκληρωθεί ο γρίφος.";
            } else {
                feedbackMessage = "Έχεις ήδη καταχωρίσει τη συνεισφορά σου (" + afterContributors + "/"
                        + requiredContributors + "). Αναμονή από συμπαίκτη.";
            }
        }

        sessionRepository.save(session);

        List<String> unlockedCodes = outcome.newlyUnlockedPuzzles().stream()
                .map(Puzzle::getCode)
                .toList();

        PuzzleAttemptResponse response = new PuzzleAttemptResponse(
                outcome.solved(),
                outcome.alreadySolved(),
                outcome.revealedClue(),
                unlockedCodes,
                outcome.missionCompleted(),
                session.getDurationSeconds()
        );
        response.setCollaborativeCount((int) afterContributors);
        response.setCollaborativeRequired(
                targetPuzzle.getType() == PuzzleType.COLLABORATIVE ? requiredContributors : 1
        );
        response.setMessage(feedbackMessage);
        return response;
    }

    private long countContributors(MissionSession session, String prefix) {
        return session.getCollaborativeContributions().stream()
                .filter(entry -> entry != null && entry.startsWith(prefix))
                .count();
    }

    private String resolveHintAuthor(HintRequest request) {
        if (request != null && request.getAuthorName() != null && !request.getAuthorName().isBlank()) {
            return request.getAuthorName().trim();
        }
        return resolveAuthorName(request != null ? request.getUserId() : null);
    }

    private String resolveAuthorName(Long userId) {
        if (userId == null) {
            return "System";
        }
        return userRepository.findById(userId)
                .map(User::getUsername)
                .orElse("Player #" + userId);
    }
}