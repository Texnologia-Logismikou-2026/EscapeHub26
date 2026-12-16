package org.example.escapehubbackend.external;
import org.example.escapehubbackend.external.wikidata.WikidataClient;

import org.example.escapehubbackend.controller.BookAuthorController;
import org.example.escapehubbackend.external.ExternalApiException;
import org.example.escapehubbackend.external.ExternalDataService;
import org.example.escapehubbackend.external.ExternalHttpClient;
import org.example.escapehubbackend.external.snapshot.SnapshotStore;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WikidataClientResilienceTest {

    @Test
    void cachesEntitiesInMemoryAndParsesMission2Properties() {
        AtomicInteger httpCalls = new AtomicInteger(0);

        String verneJson = """
                {
                  "entities": {
                    "Q33977": {
                      "id": "Q33977",
                      "labels": { "en": { "language": "en", "value": "Jules Verne" } },
                      "claims": {
                        "P27": [{ "mainsnak": { "datavalue": { "value": { "id": "Q142" } } } }],
                        "P569": [{ "mainsnak": { "datavalue": { "value": { "time": "+1828-02-08T00:00:00Z" } } } }],
                        "P570": [{ "mainsnak": { "datavalue": { "value": { "time": "+1905-03-24T00:00:00Z" } } } }]
                      }
                    }
                  }
                }
                """;

        String franceJson = """
                {
                  "entities": {
                    "Q142": {
                      "id": "Q142",
                      "labels": { "en": { "language": "en", "value": "France" } },
                      "claims": {}
                    }
                  }
                }
                """;

        ExternalHttpClient stubHttp = new ExternalHttpClient(
                HttpClient.newHttpClient(), "EscapeHub-Test", Duration.ofSeconds(2)) {
            @Override
            public String get(URI uri) {
                httpCalls.incrementAndGet();
                if (uri.toString().contains("Q142")) {
                    return franceJson;
                }
                return verneJson;
            }
        };

        SnapshotStore emptySnapshots = mock(SnapshotStore.class);
        when(emptySnapshots.find(anyString())).thenReturn(Optional.empty());

        WikidataClient client = new WikidataClient(stubHttp, emptySnapshots);


        assertThat(client.getCountryOfCitizenshipName("Q33977")).contains("France");
        int callsAfterFirstLookup = httpCalls.get();
        assertThat(callsAfterFirstLookup).isEqualTo(2);


        assertThat(client.getCountryOfCitizenshipName("Q33977")).contains("France");
        assertThat(client.getBirthYear("Q33977")).contains(1828);
        assertThat(client.getDeathYear("Q33977")).contains(1905);
        assertThat(httpCalls.get()).isEqualTo(callsAfterFirstLookup);
    }

    @Test
    void controllerReturnsSafeFallbackInsteadOf500WhenExternalApiFails() {
        ExternalHttpClient failingHttp = new ExternalHttpClient(
                HttpClient.newHttpClient(), "EscapeHub-Test", Duration.ofSeconds(1)) {
            @Override
            public String get(URI uri) {
                throw new ExternalApiException(
                        ExternalApiException.Reason.TIMEOUT, "Simulated timeout");
            }
        };

        SnapshotStore emptySnapshots = mock(SnapshotStore.class);
        when(emptySnapshots.find(anyString())).thenReturn(Optional.empty());

        WikidataClient wikidataClient = new WikidataClient(failingHttp, emptySnapshots);
        ExternalDataService failingDataService = mock(ExternalDataService.class);
        when(failingDataService.findBookAuthor(anyString()))
                .thenThrow(new ExternalApiException(ExternalApiException.Reason.UNAVAILABLE, "API down"));

        BookAuthorController controller = new BookAuthorController(failingDataService, wikidataClient);


        ResponseEntity<?> wikidataResp = controller.investigate("Q33977");
        assertThat(wikidataResp.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> wikidataBody = (Map<String, Object>) wikidataResp.getBody();
        assertThat(wikidataBody).containsEntry("fallback", true);


        ResponseEntity<?> bookResp = controller.investigate("Dune");
        assertThat(bookResp.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> bookBody = (Map<String, Object>) bookResp.getBody();
        assertThat(bookBody).containsEntry("fallback", true);
    }
}