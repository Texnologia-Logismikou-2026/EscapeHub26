package org.example.escapehubbackend.engine;

import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.Puzzle;
import org.example.escapehubbackend.model.PuzzleType;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class CollaborativePuzzleValidator implements PuzzleValidator {

    @Override
    public PuzzleType supportedType() {
        return PuzzleType.COLLABORATIVE;
    }

    @Override
    public boolean validate(Puzzle puzzle, MissionSession session, PuzzleAttemptContext context) {
        if (context == null || context.userId() == null || context.answer() == null || puzzle.getExpectedAnswer() == null) {
            return false;
        }

        String submitted = context.answer().trim();
        String expected = puzzle.getExpectedAnswer().trim();
        if (submitted.isEmpty() || expected.isEmpty()) {
            return false;
        }

        int required = Math.max(1, context.requiredContributors());
        String contribPrefix = puzzle.getId() + ":";
        List<String> asymmetricParts = extractAsymmetricParts(expected, required);

        // Full answer confirmation (works in both Solo and Co-op, plus explicit "|" joined with "-" or "|")
        boolean matchesFull = submitted.equalsIgnoreCase(expected)
                || (expected.contains("|") && submitted.equalsIgnoreCase(String.join("-", asymmetricParts)));

        if (matchesFull) {
            session.getCollaborativeContributions().add(contribPrefix + context.userId());
            if (!asymmetricParts.isEmpty()) {
                for (int i = 0; i < asymmetricParts.size(); i++) {
                    session.getCollaborativeContributions().add(partEntry(puzzle.getId(), i, context.userId()));
                }
            }
            return countDistinctContributors(session, contribPrefix) >= required;
        }

        // Asymmetric partial-key submission (only active in Co-op when required >= 2)
        if (required >= 2 && !asymmetricParts.isEmpty()) {
            int matchedPartIndex = -1;
            for (int i = 0; i < asymmetricParts.size(); i++) {
                if (submitted.equalsIgnoreCase(asymmetricParts.get(i))) {
                    matchedPartIndex = i;
                    break;
                }
            }
            if (matchedPartIndex < 0) {
                return false;
            }

            session.getCollaborativeContributions().add(contribPrefix + context.userId());
            session.getCollaborativeContributions().add(partEntry(puzzle.getId(), matchedPartIndex, context.userId()));

            long distinctContributors = countDistinctContributors(session, contribPrefix);
            boolean allPartsCovered = areAllPartsCovered(session, puzzle.getId(), asymmetricParts.size());
            return distinctContributors >= required && allPartsCovered;
        }

        return false;
    }

    private List<String> extractAsymmetricParts(String expected, int requiredContributors) {
        if (expected.contains("|")) {
            List<String> parts = Arrays.stream(expected.split("\\|"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            return parts.size() >= 2 ? parts : List.of();
        }
        if (requiredContributors >= 2 && expected.contains("-")) {
            List<String> parts = Arrays.stream(expected.split("-"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            if (parts.size() == 2) {
                return parts;
            }
        }
        return List.of();
    }

    private String partEntry(Long puzzleId, int partIndex, Long userId) {
        return "part:" + puzzleId + ":" + partIndex + ":" + userId;
    }

    private long countDistinctContributors(MissionSession session, String prefix) {
        return session.getCollaborativeContributions().stream()
                .filter(entry -> entry != null && entry.startsWith(prefix))
                .count();
    }

    private boolean areAllPartsCovered(MissionSession session, Long puzzleId, int totalParts) {
        String partPrefix = "part:" + puzzleId + ":";
        Set<Integer> coveredIndices = session.getCollaborativeContributions().stream()
                .filter(entry -> entry != null && entry.startsWith(partPrefix))
                .map(entry -> {
                    String rest = entry.substring(partPrefix.length());
                    int sep = rest.indexOf(':');
                    if (sep <= 0) {
                        return -1;
                    }
                    try {
                        return Integer.parseInt(rest.substring(0, sep));
                    } catch (NumberFormatException e) {
                        return -1;
                    }
                })
                .filter(idx -> idx >= 0)
                .collect(Collectors.toSet());
        return coveredIndices.size() >= totalParts;
    }
}