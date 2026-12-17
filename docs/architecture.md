# Αρχιτεκτονική & Βάση Δεδομένων — EscapeHub `v1.0.0`

## 1. Επισκόπηση

Το EscapeHub είναι μια web εφαρμογή συνεργατικών αποστολών μυστηρίου (escape room).
Αποτελείται από ένα απλό web frontend, ένα backend σε **Java / Spring Boot**, μια βάση **PostgreSQL** και δύο εξωτερικές δημόσιες πηγές δεδομένων (**Open Library** και **Wikidata**).

```mermaid
flowchart LR
    UI["Frontend<br/>(static: index.html, script.js, style.css)"]
    subgraph Backend["Spring Boot backend"]
        C["Controllers<br/>(REST /api/...)"]
        S["Services<br/>(Team, Auth, MissionSession, MissionGameplay)"]
        E["Rule Engine<br/>(MissionRuleEngine + validators)"]
        X["External package<br/>(OpenLibraryClient, WikidataClient, snapshots)"]
        R["Repositories<br/>(Spring Data JPA)"]
    end
    DB[("PostgreSQL")]
    OL["Open Library API"]
    WD["Wikidata API"]

    UI -- "HTTP / JSON" --> C
    C --> S
    S --> E
    S --> R
    C --> X
    S --> X
    R --> DB
    X -- "HTTPS (timeout, User-Agent)" --> OL
    X -- "HTTPS (timeout, User-Agent)" --> WD
```

## 2. Επίπεδα (layers)

| Επίπεδο | Πακέτο | Ρόλος |
|---|---|---|
| Frontend | `src/main/resources/static/` | Οθόνες του παιχνιδιού. Καλεί το REST API με JSON. |
| Controllers | `controller/`, `singupController/` | Δέχονται τα HTTP αιτήματα και επιστρέφουν JSON. Δεν περιέχουν επιχειρησιακή λογική. |
| Χειρισμός σφαλμάτων | `controller/GlobalExceptionHandler` | Μετατρέπει κάθε exception σε ενιαία απάντηση `{timestamp, status, error, message}` με τον σωστό κωδικό HTTP. |
| Services | `service/`, `authService/` | Επιχειρησιακή λογική: ομάδες, εγγραφή/σύνδεση, sessions αποστολών, υποβολή απαντήσεων, hints. |
| Rule Engine | `engine/` | Κανόνες ξεκλειδώματος γρίφων και επικύρωση απαντήσεων ανά τύπο γρίφου. |
| Αποστολές | `mission/` + `resources/missions/*.json` | Οι αποστολές ορίζονται σε JSON, φορτώνονται από τον `MissionDefinitionLoader` και αποθηκεύονται στη βάση από τον `MissionDefinitionSeeder`. |
| Εξωτερικά APIs | `external/` | Κλήσεις σε Open Library και Wikidata με timeout, User-Agent, χειρισμό σφαλμάτων και snapshots. Λεπτομέρειες: [`external-package.md`](external-package.md). |
| Δεδομένα | `model/`, `repository/` | Οντότητες JPA και repositories (Spring Data). |

## 3. ERD — Διάγραμμα βάσης δεδομένων

```mermaid
erDiagram
    USERS {
        Long id PK
        String username
        String email
        String password
    }
    TEAMS {
        Long id PK
        String name
        Long creatorId
    }
    TEAM_MEMBERS {
        Long team_id FK
        Long user_id FK
    }
    MISSIONS {
        Long id PK
        String code
        String title
        String description
        String category
        Integer minPlayers
        Integer maxPlayers
    }
    PUZZLES {
        Long id PK
        Long missionId
        String code
        PuzzleType type
        String expectedAnswer
        String clueReward
        boolean finalStage
    }
    MISSION_SESSIONS {
        Long id PK
        Long teamId
        Long missionId
        SessionStatus status
        int hintsUsed
        long hintPenaltySeconds
        LocalDateTime startedAt
        LocalDateTime completedAt
    }
    DIARY_ENTRIES {
        Long id PK
        Long teamId
        String authorName
        String content
        LocalDateTime createdAt
    }

    TEAMS ||--o{ TEAM_MEMBERS : "έχει μέλη"
    USERS ||--o{ TEAM_MEMBERS : "ανήκει σε"
    MISSIONS ||--o{ PUZZLES : "missionId"
    TEAMS ||--o{ MISSION_SESSIONS : "teamId"
    MISSIONS ||--o{ MISSION_SESSIONS : "missionId"
    TEAMS ||--o{ DIARY_ENTRIES : "teamId"
```

**Σημειώσεις:**

- Η μόνη σχέση JPA είναι η **`@ManyToMany`** μεταξύ `Team` και `User` (πίνακας σύνδεσης με `team_id` και `user_id`).
- Οι υπόλοιπες σχέσεις (`missionId`, `teamId`) είναι **λογικές**: αποθηκεύονται ως απλά πεδία `Long`, χωρίς `@ManyToOne`.
- Οι λίστες αποθηκεύονται σε βοηθητικούς πίνακες (`@ElementCollection`):
  - `puzzle_required_clues`, `puzzle_hints` (ανά γρίφο)
  - `mission_session_solved_puzzles`, `mission_session_unlocked_evidence`, `mission_session_unlocked_puzzles`, `mission_session_collab_contributions`, `mission_session_used_hints` (ανά session)

## 4. Rule Engine

Ο `MissionRuleEngine` αποφασίζει αν μια απάντηση μπορεί να υποβληθεί και αν είναι σωστή:

1. **Έλεγχος κατάστασης session.** Αν η session έχει εγκαταλειφθεί, πετάει `IllegalStateException` → **409 Conflict**.
2. **Έλεγχος ξεκλειδώματος (anti-bypass).** Αν ο γρίφος δεν έχει ξεκλειδωθεί ακόμη (δεν έχουν λυθεί οι προαπαιτούμενοι γρίφοι ή δεν έχουν συλλεχθεί τα απαιτούμενα clues), πετάει `PuzzleLockedException` → **403 Forbidden**. Έτσι, ένα απευθείας αίτημα στο backend δεν μπορεί να παρακάμψει τη σειρά της αποστολής.
3. **Επικύρωση ανά τύπο γρίφου.** Για κάθε `PuzzleType` υπάρχει validator (μοτίβο *strategy*). Αν δεν υπάρχει validator για τον τύπο, πετάει `IllegalStateException`.
4. **Ενημέρωση προόδου.** Μια σωστή απάντηση προσθέτει τον γρίφο στα `solvedPuzzles`, ξεκλειδώνει το `clueReward` και τους επόμενους γρίφους. Ο τελικός γρίφος (`finalStage`) ολοκληρώνει την αποστολή και καταγράφει το `completedAt`.

Οι αποστολές είναι **data-driven**: μια νέα αποστολή (π.χ. `mission-2.json`) προστίθεται ως αρχείο JSON, χωρίς αλλαγή στον κώδικα του μηχανισμού.

## 5. Ροή Co-op

1. Οι παίκτες δημιουργούν ή μπαίνουν σε μια **ομάδα** (`/api/teams`).
2. Η ομάδα ξεκινά μια **session** για μια αποστολή (`POST /api/sessions/start`). Η session ανήκει στην ομάδα (`teamId`), όχι σε έναν παίκτη.
3. Κάθε παίκτης υποβάλλει απαντήσεις με το δικό του `userId` (`POST /api/sessions/{sessionId}/puzzles/{puzzleId}/attempt`).
4. Τα ευρήματα καταγράφονται στο **κοινό ημερολόγιο** της ομάδας (`/api/diary`).
5. Οι **συνεργατικοί γρίφοι** ελέγχονται από τον `CollaborativePuzzleValidator`, ο οποίος συγκεντρώνει τις συνεισφορές των παικτών στο `collaborativeContributions` της session. Ο γρίφος λύνεται μόνο όταν συνεισφέρουν οι απαιτούμενοι παίκτες.
6. Η πρόοδος είναι κοινή για όλη την ομάδα (`GET /api/sessions/teams/{teamId}/missions/{missionId}/progress`).

## 6. Τεχνικές αποφάσεις (ADR)

### ADR-1 — Στρατηγική snapshots για τα εξωτερικά APIs
- **Πλαίσιο:** Οι σωστές απαντήσεις δεν πρέπει να αλλάζουν όταν αλλάζουν τα δεδομένα του Open Library ή του Wikidata, και τα tests δεν πρέπει να εξαρτώνται από ζωντανά APIs.
- **Απόφαση:** Αποθηκευμένες απαντήσεις JSON στο `src/main/resources/snapshots/`. Όταν υπάρχει snapshot, χρησιμοποιείται αντί για κλήση δικτύου. Τα unit tests χρησιμοποιούν mocks.
- **Συνέπειες:** Σταθερές αποστολές και γρήγορα tests. Τα snapshots ενημερώνονται χειροκίνητα. Λεπτομέρειες: [`snapshots.md`](snapshots.md).

### ADR-2 — Μοντέλο περιγραφής αποστολών σε JSON
- **Πλαίσιο:** Νέες αποστολές πρέπει να προστίθενται χωρίς αλλαγή του μηχανισμού.
- **Απόφαση:** Κάθε αποστολή είναι ένα αρχείο στο `resources/missions/`, με γρίφους, στοιχεία (evidence), clues και κανόνες ξεκλειδώματος. Ο `MissionDefinitionSeeder` τα αποθηκεύει idempotently στη βάση.
- **Συνέπειες:** Η 2η αποστολή προστέθηκε μόνο με νέο JSON. Δεν υπάρχει γενική γλώσσα κανόνων: νέοι *τύποι* γρίφων απαιτούν νέο validator.

### ADR-3 — Ενιαίος χειρισμός σφαλμάτων
- **Απόφαση:** Ένας `@RestControllerAdvice` (`GlobalExceptionHandler`) αντιστοιχίζει τα exceptions σε κωδικούς HTTP: `PuzzleLockedException` → 403, `IllegalArgumentException` → 400, `IllegalStateException` → 409, `ResponseStatusException` → ο κωδικός της.
- **Συνέπειες:** Ενιαία μορφή σφαλμάτων για το frontend. Εξαίρεση: ο `singupController` έχει δικό του handler, που επιστρέφει 400 για όλα τα σφάλματα αυθεντικοποίησης (βλ. [`testing-report.md`](testing-report.md)).
