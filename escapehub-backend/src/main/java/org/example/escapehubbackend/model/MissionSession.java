package org.example.escapehubbackend.model;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "mission_sessions")
public class MissionSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false)
    private Long missionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SessionStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_session_solved_puzzles", joinColumns = @JoinColumn(name = "session_id"))
    @Column(name = "puzzle")
    private List<String> solvedPuzzles = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_session_unlocked_evidence", joinColumns = @JoinColumn(name = "session_id"))
    @Column(name = "evidence")
    private List<String> unlockedEvidence = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_session_collab_contributions", joinColumns = @JoinColumn(name = "session_id"))
    @Column(name = "contribution")
    private Set<String> collaborativeContributions = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_session_used_hints", joinColumns = @JoinColumn(name = "session_id"))
    @Column(name = "hint_key")
    private Set<String> usedHints = new HashSet<>();

    @Column(nullable = false, columnDefinition = "integer default 0")
    private int hintsUsed = 0;

    @Column(nullable = false, columnDefinition = "bigint default 0")
    private long hintPenaltySeconds = 0L;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_session_unlocked_puzzles", joinColumns = @JoinColumn(name = "session_id"))
    @Column(name = "puzzle_id")
    private Set<Long> unlockedPuzzleIds = new HashSet<>();

    public MissionSession() {
        this.status = SessionStatus.IN_PROGRESS;
        this.startedAt = LocalDateTime.now();
    }

    public MissionSession(Long teamId, Long missionId) {
        this.teamId = teamId;
        this.missionId = missionId;
        this.status = SessionStatus.IN_PROGRESS;
        this.startedAt = LocalDateTime.now();
    }

    public boolean isCompleted() {
        return this.status == SessionStatus.COMPLETED;
    }

    public boolean isAbandoned() {
        return this.status == SessionStatus.ABANDONED;
    }

    public void completeSession(LocalDateTime timestamp) {
        this.status = SessionStatus.COMPLETED;
        this.completedAt = timestamp != null ? timestamp : LocalDateTime.now();
    }

    public void abandonSession(LocalDateTime timestamp) {
        this.status = SessionStatus.ABANDONED;
        this.completedAt = timestamp != null ? timestamp : LocalDateTime.now();
    }

    public Long getCompletionTimeSeconds() {
        if (startedAt == null || completedAt == null) {
            return null;
        }
        return Math.max(0L, Duration.between(startedAt, completedAt).getSeconds());
    }

    public Long getDurationSeconds() {
        LocalDateTime end = completedAt != null ? completedAt : LocalDateTime.now();
        return startedAt != null ? Math.max(0L, Duration.between(startedAt, end).getSeconds()) : 0L;
    }

    public Set<String> getUsedHints() { return usedHints; }
    public void setUsedHints(Set<String> usedHints) {
        this.usedHints = usedHints != null ? usedHints : new HashSet<>();
    }

    public int getHintsUsed() { return hintsUsed; }
    public void setHintsUsed(int hintsUsed) { this.hintsUsed = Math.max(0, hintsUsed); }

    public long getHintPenaltySeconds() { return hintPenaltySeconds; }
    public void setHintPenaltySeconds(long hintPenaltySeconds) {
        this.hintPenaltySeconds = Math.max(0L, hintPenaltySeconds);
    }

    public void setCollaborativeContributions(Set<String> collaborativeContributions) {
        this.collaborativeContributions = collaborativeContributions != null ? collaborativeContributions : new HashSet<>();
    }

    public Set<String> getCollaborativeContributions() { return collaborativeContributions; }

    public Set<Long> getUnlockedPuzzleIds() { return unlockedPuzzleIds; }
    public void setUnlockedPuzzleIds(Set<Long> unlockedPuzzleIds) {
        this.unlockedPuzzleIds = unlockedPuzzleIds != null ? unlockedPuzzleIds : new HashSet<>();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTeamId() { return teamId; }
    public void setTeamId(Long teamId) { this.teamId = teamId; }

    public Long getMissionId() { return missionId; }
    public void setMissionId(Long missionId) { this.missionId = missionId; }

    public SessionStatus getStatus() { return status; }
    public void setStatus(SessionStatus status) { this.status = status; }

    public List<String> getSolvedPuzzles() { return solvedPuzzles; }
    public void setSolvedPuzzles(List<String> solvedPuzzles) {
        this.solvedPuzzles = solvedPuzzles != null ? solvedPuzzles : new ArrayList<>();
    }

    public List<String> getUnlockedEvidence() { return unlockedEvidence; }
    public void setUnlockedEvidence(List<String> unlockedEvidence) {
        this.unlockedEvidence = unlockedEvidence != null ? unlockedEvidence : new ArrayList<>();
    }

    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
}