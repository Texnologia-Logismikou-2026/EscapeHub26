# EscapeHub — Οδηγός Παρουσίασης & Demo (Issue #46)

Ο παρών οδηγός περιγράφει βήμα προς βήμα τη λειτουργία του **EscapeHub**, την αρχιτεκτονική του, την επέκταση με τη **2η Αποστολή (`verne-cipher-vault`)**, καθώς και τον τρόπο επίδειξης σε **Solo** και **Co-op (2 παίκτες)** λειτουργία.

---

## 1. Αρχιτεκτονική & Βασικά Χαρακτηριστικά

* **Data-Driven Mission Engine:** Οι αποστολές ορίζονται σε αρχεία JSON (`src/main/resources/missions/*.json`) και φορτώνονται δυναμικά από τον `MissionDefinitionLoader`, ενώ ο `MissionDefinitionSeeder` τις αποθηκεύει idempotently στη βάση δεδομένων.
* **Εξωτερικά APIs με Caching & Resilience:**
    * **Open Library API** (`/search.json`, `/authors/{id}.json`) για βιβλιογραφικά δεδομένα και ημερομηνίες.
    * **Wikidata API** (`Special:EntityData/{QID}.json`) για ιστορικές οντότητες και ιδιότητες (`P19`, `P27`, `P569`, `P570`, `P800`).
    * **In-Memory Caching (`ConcurrentHashMap`) & Snapshots:** Αποφυγή επαναλαμβανόμενων HTTP κλήσεων και εφεδρική λειτουργία μέσω local snapshots (`src/main/resources/snapshots/`).
    * **Safe Fallback:** Σε περίπτωση timeout ή αποτυχίας εξωτερικού API, ο `BookAuthorController` επιστρέφει ασφαλή εφεδρική απάντηση (`200 OK` με `"fallback": true`) χωρίς `500 Internal Server Error`.
* **Anti-Bypass Rule Engine (`MissionRuleEngine`):** Κάθε γρίφος ελέγχει αν έχουν λυθεί οι προαπαιτούμενοι γρίφοι (`unlockRule`) και αν έχουν συλλεχθεί τα απαραίτητα clues πριν επιτρέψει την υποβολή απάντησης.

---

## 2. Εκκίνηση της Εφαρμογής

1. Από το directory `escapehub-backend/`, εκκινήστε τον server:
   ```bash
   ./mvnw spring-boot:run