package org.example.escapehubbackend.dto;

import org.example.escapehubbackend.model.SessionStatus;

import java.util.ArrayList;
import java.util.List;

public class MissionProgressResponse {
    private Long teamId;
    private Long missionId;
    private Long sessionId;
    private SessionStatus status;
    private int solvedPuzzlesCount;
    private int totalPuzzlesCount;
    private double completionPercentage;
    private List<String> solvedPuzzles = new ArrayList<>();
    private List<String> unlockedEvidence = new ArrayList<>();
    private int attemptsCount;
    private int hintsUsed;
    private long hintPenaltySeconds;
    private long elapsedSeconds;
    private long effectiveSeconds;
    private int finalScore;

    public MissionProgressResponse() {}

    public Long getTeamId() { return teamId; }
    public void setTeamId(Long teamId) { this.teamId = teamId; }

    public Long getMissionId() { return missionId; }
    public void setMissionId(Long missionId) { this.missionId = missionId; }

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }

    public SessionStatus getStatus() { return status; }
    public void setStatus(SessionStatus status) { this.status = status; }

    public int getSolvedPuzzlesCount() { return solvedPuzzlesCount; }
    public void setSolvedPuzzlesCount(int solvedPuzzlesCount) { this.solvedPuzzlesCount = solvedPuzzlesCount; }

    public int getTotalPuzzlesCount() { return totalPuzzlesCount; }
    public void setTotalPuzzlesCount(int totalPuzzlesCount) { this.totalPuzzlesCount = totalPuzzlesCount; }

    public double getCompletionPercentage() { return completionPercentage; }
    public void setCompletionPercentage(double completionPercentage) { this.completionPercentage = completionPercentage; }

    public List<String> getSolvedPuzzles() { return solvedPuzzles; }
    public void setSolvedPuzzles(List<String> solvedPuzzles) {
        this.solvedPuzzles = solvedPuzzles != null ? new ArrayList<>(solvedPuzzles) : new ArrayList<>();
    }

    public List<String> getUnlockedEvidence() { return unlockedEvidence; }
    public void setUnlockedEvidence(List<String> unlockedEvidence) {
        this.unlockedEvidence = unlockedEvidence != null ? new ArrayList<>(unlockedEvidence) : new ArrayList<>();
    }

    public int getAttemptsCount() { return attemptsCount; }
    public void setAttemptsCount(int attemptsCount) { this.attemptsCount = attemptsCount; }

    public int getHintsUsed() { return hintsUsed; }
    public void setHintsUsed(int hintsUsed) { this.hintsUsed = hintsUsed; }

    public long getHintPenaltySeconds() { return hintPenaltySeconds; }
    public void setHintPenaltySeconds(long hintPenaltySeconds) { this.hintPenaltySeconds = hintPenaltySeconds; }

    public long getElapsedSeconds() { return elapsedSeconds; }
    public void setElapsedSeconds(long elapsedSeconds) { this.elapsedSeconds = elapsedSeconds; }

    public long getEffectiveSeconds() { return effectiveSeconds; }
    public void setEffectiveSeconds(long effectiveSeconds) { this.effectiveSeconds = effectiveSeconds; }

    public int getFinalScore() { return finalScore; }
    public void setFinalScore(int finalScore) { this.finalScore = finalScore; }
}
