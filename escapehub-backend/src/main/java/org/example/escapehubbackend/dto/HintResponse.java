package org.example.escapehubbackend.dto;

public class HintResponse {
    private Long sessionId;
    private Long puzzleId;
    private String stageCode;
    private String hint;
    private int hintNumber;
    private int remainingHints;
    private boolean exhausted;
    private long penaltySecondsAdded;
    private long totalHintPenaltySeconds;
    private int scorePenalty;
    private int totalScorePenalty;
    private String message;

    public HintResponse() {}

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }

    public Long getPuzzleId() { return puzzleId; }
    public void setPuzzleId(Long puzzleId) { this.puzzleId = puzzleId; }

    public String getStageCode() { return stageCode; }
    public void setStageCode(String stageCode) { this.stageCode = stageCode; }

    public String getHint() { return hint; }
    public void setHint(String hint) { this.hint = hint; }

    public int getHintNumber() { return hintNumber; }
    public void setHintNumber(int hintNumber) { this.hintNumber = hintNumber; }

    public int getRemainingHints() { return remainingHints; }
    public void setRemainingHints(int remainingHints) { this.remainingHints = remainingHints; }

    public boolean isExhausted() { return exhausted; }
    public void setExhausted(boolean exhausted) { this.exhausted = exhausted; }

    public long getPenaltySecondsAdded() { return penaltySecondsAdded; }
    public void setPenaltySecondsAdded(long penaltySecondsAdded) { this.penaltySecondsAdded = penaltySecondsAdded; }

    public long getTotalHintPenaltySeconds() { return totalHintPenaltySeconds; }
    public void setTotalHintPenaltySeconds(long totalHintPenaltySeconds) { this.totalHintPenaltySeconds = totalHintPenaltySeconds; }

    public int getScorePenalty() { return scorePenalty; }
    public void setScorePenalty(int scorePenalty) { this.scorePenalty = scorePenalty; }

    public int getTotalScorePenalty() { return totalScorePenalty; }
    public void setTotalScorePenalty(int totalScorePenalty) { this.totalScorePenalty = totalScorePenalty; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
