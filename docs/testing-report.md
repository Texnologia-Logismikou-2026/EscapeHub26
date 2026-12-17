# Testing Report — EscapeHub `v1.0.0`

## 1. Σύνοψη

| | |
|---|---|
| Συνολικά tests | **71** |
| Επιτυχή | **71** |
| Αποτυχίες / σφάλματα | **0** |
| Εντολή | `./mvnw test` (από το `escapehub-backend/`) |
| CI | Εκτελούνται σε κάθε pull request μέσω GitHub Actions (`.github/workflows/ci.yml`) |

Τα βασικά tests **δεν εξαρτώνται από ζωντανά δημόσια APIs**: χρησιμοποιούν mocks (Mockito), snapshots και βάση H2 στη μνήμη.

## 2. Tests ανά κατηγορία

### Unit tests

| Κλάση | Tests | Τι ελέγχει |
|---|---|---|
| `external.OpenLibraryClientTest` | 10 | Αναζήτηση βιβλίου και συγγραφέα, σφάλματα HTTP, timeout, μη έγκυρο JSON, snapshots |
| `external.WikidataClientTest` | 8 | Ανάγνωση προσώπου, σχέσεις P22/P25/P26, 429, 503, timeout, μη έγκυρο JSON |
| `external.ExternalHttpClientTest` | 7 | User-Agent, timeout, 404, 429, 503, σφάλμα δικτύου |
| `external.ExternalDataServiceTest` | 4 | Αλυσίδα βιβλίο → συγγραφέας → πρόσωπο, μερικά αποτελέσματα |
| `external.WikidataClientResilienceTest` | 2 | Ανθεκτικότητα σε αποτυχίες του Wikidata |
| `engine.MissionRuleEngineTest` | 6 | Κανόνες ξεκλειδώματος, anti-bypass, επικύρωση απαντήσεων |
| `service.TeamServiceTest` | 3 | Δημιουργία και είσοδος σε ομάδα |
| `service.MissionProgressServiceTest` | 1 | Υπολογισμός προόδου |
| `service.MissionGameplayHintTest` | 1 | Hints και χρονική ποινή |
| `mission.MissionDefinitionLoaderTest` | 3 | Φόρτωση αποστολών από JSON |
| `mission.MissionDefinitionSeederTest` | 4 | Idempotent αποθήκευση αποστολών στη βάση |
| `MissionSessionTest` | 1 | Οντότητα session |

### Integration / API tests

| Κλάση | Tests | Τι ελέγχει |
|---|---|---|
| `engine.Task1CoreEngineAndLifecycleTest` | 4 | Κύκλος ζωής αποστολής: έναρξη, ξεκλείδωμα, ολοκλήρωση |
| `controller.MissionSessionControllerTest` | 2 | Υποβολή απάντησης: `200` και `403` σε απόπειρα παράκαμψης |
| `EscapehubBackendApplicationTests` | 1 | Εκκίνηση του Spring context |

### Negative-case API tests (νέα)

| Κλάση | Tests | Σενάρια |
|---|---|---|
| `controller.TeamControllerNegativeTest` | 7 | Ανύπαρκτη ομάδα `404`, διπλό join `409`, ανύπαρκτος χρήστης `404`, μη αριθμητικό `teamId` `400`, διπλό όνομα ομάδας `409`, κενό όνομα `400`, ανύπαρκτη ομάδα με όνομα `404` |
| `controller.GameplayNegativeTest` | 4 | Εγκαταλελειμμένη session `409`, ανύπαρκτη session `400`, γρίφος εκτός αποστολής `400`, μη έγκυρο JSON `400` |
| `controller.AuthControllerNegativeTest` | 3 | Username που υπάρχει ήδη `400`, κενά πεδία `400`, λάθος κωδικός `400` |

Κάθε negative test ελέγχει τον **ακριβή** κωδικό HTTP και το μήνυμα σφάλματος. Τα services είναι mocked και πετούν **τα ίδια exceptions** με τον πραγματικό κώδικα (επιβεβαιώθηκε με αναζήτηση στα `TeamService`, `MissionGameplayService`, `MissionRuleEngine` και `authService`).

## 3. Κρίσιμα σενάρια της εκφώνησης (§4.3)

| # | Σενάριο | Κάλυψη |
|---|---|---|
| 1 | Μεταβάσεις κατάστασης αποστολής | `Task1CoreEngineAndLifecycleTest`, `MissionRuleEngineTest` |
| 2 | Ολοκλήρωση με δύο διαφορετικές σειρές διερεύνησης | `Task1CoreEngineAndLifecycleTest` (_να επιβεβαιωθεί ότι ελέγχονται δύο σειρές_) |
| 3 | Αποτυχία, καθυστέρηση ή απρόσμενη απόκριση εξωτερικού API | `OpenLibraryClientTest`, `WikidataClientTest`, `ExternalHttpClientTest`, `WikidataClientResilienceTest` |
| 4 | Απόπειρα παράκαμψης κανόνων μέσω απευθείας αιτήματος | `MissionSessionControllerTest` (`403`), `MissionRuleEngineTest` |
| 5 | Ταυτόχρονη ενημέρωση του κοινού ημερολογίου | ⚠️ Δεν καλύπτεται ακόμη από αυτοματοποιημένο test |

## 4. Regression testing

Όλα τα tests εκτελούνται σε κάθε pull request από το CI. Ένα PR δεν γίνεται merge στο `main` αν το CI δεν είναι πράσινο, οπότε κάθε αλλαγή ελέγχεται απέναντι σε όλη τη σουίτα.

## 5. Mutation testing (PITest)

Το PITest είναι ρυθμισμένο στο `pom.xml` (`pitest-maven` 1.19.4 με `pitest-junit5-plugin` 1.2.3).

Εκτέλεση:

```bash
cd escapehub-backend
./mvnw org.pitest:pitest-maven:mutationCoverage
```

Η αναφορά δημιουργείται στο `target/pit-reports/index.html`.

| Μετρική | Αποτέλεσμα |
|---|---|
| Mutation score | _να συμπληρωθεί_ |
| Line coverage | _να συμπληρωθεί_ |
| Test strength | _να συμπληρωθεί_ |

## 6. Γνωστά κενά που εντόπισαν τα tests

1. **Auth:** η διπλή εγγραφή επιστρέφει `400` αντί για `409`, και ο λάθος κωδικός `400` αντί για `401`. Αιτία: ο `singupController` μετατρέπει κάθε `IllegalArgumentException` σε `400`.
2. **Ανύπαρκτη session:** επιστρέφει `400` αντί για `404` (`IllegalArgumentException` στον `MissionGameplayService`).
3. **Σενάρια χωρίς exception στον κώδικα:** κενή απάντηση, ήδη λυμένο στάδιο, διπλή επιβεβαίωση από τον ίδιο παίκτη, υποβολή σε ολοκληρωμένη session (ελέγχεται μόνο η εγκαταλελειμμένη) και πρόσβαση εκτός ομάδας.
4. **Ταυτόχρονη ενημέρωση ημερολογίου:** δεν υπάρχει test.

Τα παραπάνω προτείνονται ως εργασίες για επόμενη έκδοση.
