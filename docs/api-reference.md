# API Reference — EscapeHub `v1.0.0`

Base URL (τοπικά): `http://localhost:8080`

Όλα τα endpoints δέχονται και επιστρέφουν **JSON**.

## Μορφή σφαλμάτων

Όλα τα σφάλματα (εκτός από το `/api/auth`) έχουν την ίδια μορφή, από τον `GlobalExceptionHandler`:

```json
{
  "timestamp": "2026-12-17T10:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "User is already in this team"
}
```

| Κωδικός | Πότε |
|---|---|
| `400` | Μη έγκυρο αίτημα: κενά πεδία, λάθος τύπος στο URL (π.χ. `/teams/abc/join`), μη έγκυρο JSON, ανύπαρκτη session ή γρίφος εκτός αποστολής |
| `403` | Απόπειρα υποβολής σε κλειδωμένο γρίφο (παράκαμψη κανόνων ξεκλειδώματος) |
| `404` | Ανύπαρκτη ομάδα ή χρήστης |
| `409` | Σύγκρουση κατάστασης: διπλό όνομα ομάδας, χρήστης ήδη μέλος, εγκαταλελειμμένη session |
| `500` | Απρόσμενο σφάλμα |

---

## 1. Αυθεντικοποίηση — `/api/auth`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία | Σφάλματα |
|---|---|---|---|---|
| `POST` | `/api/auth/register` | Εγγραφή νέου χρήστη | `201` | `400` (κενά πεδία, username ή email που υπάρχει ήδη) |
| `POST` | `/api/auth/login` | Σύνδεση | `200` | `400` (λάθος username ή κωδικός) |

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","email":"alice@example.org","password":"secret"}'

curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret"}'
```

> Τα σφάλματα του `/api/auth` επιστρέφονται ως `authResponse` (μήνυμα + κωδικός), όχι στη γενική μορφή.

## 2. Ομάδες — `/api/teams`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία | Σφάλματα |
|---|---|---|---|---|
| `POST` | `/api/teams/create` | Δημιουργία ομάδας | `201` | `400` κενό όνομα, `404` ανύπαρκτος χρήστης, `409` όνομα που υπάρχει ήδη |
| `POST` | `/api/teams/{teamId}/join` | Είσοδος σε ομάδα με id | `200` | `400` μη αριθμητικό `teamId`, `404` ανύπαρκτη ομάδα ή χρήστης, `409` ήδη μέλος |
| `POST` | `/api/teams/join-by-name` | Είσοδος σε ομάδα με όνομα | `200` | `400` κενό όνομα, `404` ανύπαρκτη ομάδα ή χρήστης, `409` ήδη μέλος |

```bash
curl -X POST http://localhost:8080/api/teams/1/join \
  -H "Content-Type: application/json" \
  -d '{"userId":2}'

curl -X POST http://localhost:8080/api/teams/join-by-name \
  -H "Content-Type: application/json" \
  -d '{"teamName":"Alpha","userId":2}'
```

## 3. Αποστολές — `/api/missions`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία |
|---|---|---|---|
| `GET` | `/api/missions` | Κατάλογος διαθέσιμων αποστολών | `200` |
| `GET` | `/api/missions/{id}` | Λεπτομέρειες αποστολής | `200` |
| `POST` | `/api/missions` | Δημιουργία αποστολής | `200` / `201` |
| `GET` | `/api/missions/{missionId}/puzzles` | Γρίφοι αποστολής με clues και στοιχεία (`DemoWiringController`) | `200`, `404` ανύπαρκτη αποστολή |

## 4. Sessions αποστολών — `/api/sessions`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία | Σφάλματα |
|---|---|---|---|---|
| `POST` | `/api/sessions` ή `/api/sessions/start` | Έναρξη (ή συνέχιση) session για ομάδα και αποστολή | `200` | `400` χωρίς `teamId` / `missionId`, `404` |
| `GET` | `/api/sessions/{sessionId}` | Κατάσταση session | `200` | `404` |
| `GET` | `/api/sessions/progress` | Πρόοδος (με παραμέτρους ομάδας και αποστολής) | `200` | `400` |
| `GET` | `/api/sessions/teams/{teamId}/missions/{missionId}/progress` | Πρόοδος ομάδας σε αποστολή | `200` | `404` |
| `POST` | `/api/sessions/{sessionId}/abandon` | Εγκατάλειψη session | `200` | `404` |
| `DELETE` | `/api/sessions/{sessionId}` | Διαγραφή session | `200` / `204` | `404` |

## 5. Gameplay — `/api/sessions/{sessionId}/...`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία | Σφάλματα |
|---|---|---|---|---|
| `POST` | `/api/sessions/{sessionId}/puzzles/{puzzleId}/attempt` | Υποβολή απάντησης | `200` | `400` ανύπαρκτη session ή γρίφος εκτός αποστολής ή μη έγκυρο JSON, `403` κλειδωμένος γρίφος, `409` εγκαταλελειμμένη session |
| `POST` | `/api/sessions/{sessionId}/puzzles/{puzzleId}/hint` | Αίτημα hint για γρίφο (με χρονική ποινή) | `200` | `400`, `409` |
| `POST` | `/api/sessions/{sessionId}/stages/{stageId}/hint` | Αίτημα hint για στάδιο | `200` | `400`, `409` |

```bash
curl -X POST http://localhost:8080/api/sessions/1/puzzles/10/attempt \
  -H "Content-Type: application/json" \
  -d '{"userId":1,"answer":"API_42"}'
```

Παράδειγμα απάντησης `403`:

```json
{
  "timestamp": "2026-12-17T10:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "Puzzle FINAL_STAGE is locked. Bypass attempt rejected."
}
```

## 6. Κοινό ημερολόγιο — `/api/diary`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία |
|---|---|---|---|
| `GET` | `/api/diary/team/{teamId}` | Εγγραφές του ημερολογίου της ομάδας | `200` |
| `POST` | `/api/diary` | Νέα εγγραφή (ομάδα, συντάκτης, περιεχόμενο) | `200` / `201` |
| `DELETE` | `/api/diary/{id}` | Διαγραφή εγγραφής | `200` / `204` |

## 7. Εξωτερικά δεδομένα — `/api/books`

| Μέθοδος | Endpoint | Περιγραφή | Επιτυχία |
|---|---|---|---|
| `GET` | `/api/books/author?query=<κείμενο>` | Βιβλίο → συγγραφέας (Open Library) → πρόσωπο (Wikidata) | `200`, `404` χωρίς αποτέλεσμα |
| `GET` | `/api/books/investigate` | Διερεύνηση με συνδυασμό Open Library και Wikidata | `200` |

Σε timeout ή αποτυχία εξωτερικού API, το endpoint επιστρέφει ασφαλή εφεδρική απάντηση (`"fallback": true`) αντί για `500`. Λεπτομέρειες: [`external-package.md`](external-package.md).

```bash
curl "http://localhost:8080/api/books/author?query=the%20modern%20prometheus"
```

## 8. Βοηθητικά — `/api`

| Μέθοδος | Endpoint | Περιγραφή |
|---|---|---|
| `GET` | `/api/test` | Έλεγχος ότι το backend λειτουργεί |
| `GET` | `/api/search?query=<κείμενο>` | Αναζήτηση σε αποστολές και ξεκλειδωμένα στοιχεία |
| `GET` | `/actuator/info` | Έκδοση και commit που εκτελείται |
