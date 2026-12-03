package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.external.BookAuthorLink;
import org.example.escapehubbackend.external.ExternalApiException;
import org.example.escapehubbackend.external.ExternalDataService;
import org.example.escapehubbackend.external.openlibrary.AuthorInfo;
import org.example.escapehubbackend.external.openlibrary.BookInfo;
import org.example.escapehubbackend.external.wikidata.PersonInfo;
import org.example.escapehubbackend.external.wikidata.WikidataClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/books")
public class BookAuthorController {

    private static final Pattern WIKIDATA_QID = Pattern.compile("Q\\d+");

    private final ExternalDataService externalDataService;
    private final WikidataClient wikidataClient;

    public BookAuthorController(ExternalDataService externalDataService, WikidataClient wikidataClient) {
        this.externalDataService = externalDataService;
        this.wikidataClient = wikidataClient;
    }

    @GetMapping("/author")
    public ResponseEntity<?> findAuthor(@RequestParam String query) {
        Optional<BookAuthorLink> result = externalDataService.findBookAuthor(query);
        if (result.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(result.get());
    }

    @GetMapping("/investigate")
    public ResponseEntity<?> investigate(@RequestParam String query) {
        String trimmed = query == null ? "" : query.trim();
        if (trimmed.isEmpty()) {
            return ResponseEntity.ok(Map.of(
                    "found", false,
                    "message", "Εισήγαγε τίτλο βιβλίου, συγγραφέα ή Wikidata ID (π.χ. Q33977)."
            ));
        }

        try {
            String upper = trimmed.toUpperCase(Locale.ROOT);
            if (WIKIDATA_QID.matcher(upper).matches()) {
                PersonInfo person = wikidataClient.getPerson(upper);
                String placeOfBirth = safePlaceOfBirth(person.wikidataId());

                Map<String, Object> body = new LinkedHashMap<>();
                body.put("found", true);
                body.put("source", "Wikidata");
                body.put("query", upper);
                body.put("person", toPersonMap(person, placeOfBirth));
                return ResponseEntity.ok(body);
            }

            Optional<BookAuthorLink> linkOpt = externalDataService.findBookAuthor(trimmed);
            if (linkOpt.isEmpty()) {
                return ResponseEntity.ok(Map.of(
                        "found", false,
                        "message", "Δεν βρέθηκαν αποτελέσματα στο Open Library / Wikidata για \"" + trimmed + "\"."
                ));
            }

            BookAuthorLink link = linkOpt.get();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("found", true);
            body.put("source", link.person() != null ? "Open Library + Wikidata" : "Open Library");
            body.put("query", trimmed);

            BookInfo book = link.book();
            if (book != null) {
                Map<String, Object> bookMap = new LinkedHashMap<>();
                bookMap.put("workKey", book.workKey());
                bookMap.put("title", book.title());
                bookMap.put("firstPublishYear", book.firstPublishYear());
                bookMap.put("authorNames", book.authorNames());
                body.put("book", bookMap);
            }

            AuthorInfo author = link.author();
            if (author != null) {
                Map<String, Object> authorMap = new LinkedHashMap<>();
                authorMap.put("key", author.key());
                authorMap.put("name", author.name());
                authorMap.put("birthDate", author.birthDate());
                authorMap.put("deathDate", author.deathDate());
                authorMap.put("wikidataId", author.wikidataId());
                body.put("author", authorMap);
            }

            PersonInfo person = link.person();
            if (person != null) {
                String placeOfBirth = safePlaceOfBirth(person.wikidataId());
                body.put("person", toPersonMap(person, placeOfBirth));
            }

            return ResponseEntity.ok(body);
        } catch (ExternalApiException ex) {
            return ResponseEntity.ok(Map.of(
                    "found", false,
                    "message", "Σφάλμα εξωτερικού API (" + ex.getReason() + "): " + ex.getMessage()
            ));
        }
    }

    private String safePlaceOfBirth(String wikidataId) {
        try {
            return wikidataClient.getPlaceOfBirthName(wikidataId).orElse(null);
        } catch (ExternalApiException ex) {
            return null;
        }
    }

    private Map<String, Object> toPersonMap(PersonInfo person, String placeOfBirth) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("wikidataId", person.wikidataId());
        map.put("name", person.name());
        map.put("placeOfBirth", placeOfBirth);
        map.put("fatherIds", person.fatherIds());
        map.put("motherIds", person.motherIds());
        map.put("spouseIds", person.spouseIds());
        return map;
    }
}