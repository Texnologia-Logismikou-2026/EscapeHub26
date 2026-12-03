package org.example.escapehubbackend.external.wikidata;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.example.escapehubbackend.external.ExternalApiException;
import org.example.escapehubbackend.external.ExternalHttpClient;
import org.example.escapehubbackend.external.snapshot.SnapshotStore;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Component
public class WikidataClient {

    static final String BASE_URL = "https://www.wikidata.org/wiki/Special:EntityData/";
    static final String PLACE_OF_BIRTH = "P19";
    static final String FATHER = "P22";
    static final String MOTHER = "P25";
    static final String SPOUSE = "P26";

    private static final Pattern QID = Pattern.compile("Q\\d+");
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private final ExternalHttpClient http;
    private final SnapshotStore snapshots;

    public WikidataClient(ExternalHttpClient http, SnapshotStore snapshots) {
        this.http = http;
        this.snapshots = snapshots;
    }

    public PersonInfo getPerson(String wikidataId) {
        Entity entity = fetchEntity(wikidataId);

        return new PersonInfo(
                entity.id() != null ? entity.id() : wikidataId,
                label(entity),
                relatedIds(entity, FATHER),
                relatedIds(entity, MOTHER),
                relatedIds(entity, SPOUSE));
    }

    /**
     * Resolves Wikidata property P19 (place of birth) to its human-readable label (e.g. "Nantes").
     */
    public Optional<String> getPlaceOfBirthName(String wikidataId) {
        if (wikidataId == null || !QID.matcher(wikidataId).matches()) {
            return Optional.empty();
        }
        Entity entity = fetchEntity(wikidataId);
        List<String> placeIds = relatedIds(entity, PLACE_OF_BIRTH);
        if (placeIds.isEmpty()) {
            return Optional.empty();
        }
        String placeQid = placeIds.get(0);
        if (!QID.matcher(placeQid).matches()) {
            return Optional.empty();
        }
        Entity placeEntity = fetchEntity(placeQid);
        return Optional.ofNullable(label(placeEntity));
    }

    private Entity fetchEntity(String wikidataId) {
        if (wikidataId == null || !QID.matcher(wikidataId).matches()) {
            throw new ExternalApiException(ExternalApiException.Reason.INVALID_INPUT,
                    "Invalid Wikidata id: " + wikidataId);
        }
        String json = snapshots.find("wikidata/" + wikidataId)
                .orElseGet(() -> http.get(URI.create(BASE_URL + wikidataId + ".json")));

        EntityDataResponse response = parse(json);
        if (response.entities() == null || response.entities().isEmpty()) {
            throw new ExternalApiException(ExternalApiException.Reason.INVALID_RESPONSE,
                    "No entity in Wikidata response for " + wikidataId);
        }
        return response.entities().values().iterator().next();
    }

    private static String label(Entity entity) {
        if (entity.labels() == null || entity.labels().isEmpty()) {
            return null;
        }
        Label english = entity.labels().get("en");
        if (english != null) {
            return english.value();
        }
        return entity.labels().values().iterator().next().value();
    }

    private static List<String> relatedIds(Entity entity, String property) {
        if (entity.claims() == null) {
            return List.of();
        }
        List<Claim> claims = entity.claims().getOrDefault(property, List.of());
        return claims.stream()
                .map(Claim::mainsnak)
                .filter(Objects::nonNull)
                .map(Snak::datavalue)
                .filter(Objects::nonNull)
                .map(DataValue::value)
                .filter(Map.class::isInstance)
                .map(value -> ((Map<?, ?>) value).get("id"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private static EntityDataResponse parse(String json) {
        try {
            EntityDataResponse value = MAPPER.readValue(json, EntityDataResponse.class);
            if (value == null) {
                throw new ExternalApiException(ExternalApiException.Reason.INVALID_RESPONSE,
                        "Empty JSON response from Wikidata");
            }
            return value;
        } catch (JacksonException e) {
            throw new ExternalApiException(ExternalApiException.Reason.INVALID_RESPONSE,
                    "Invalid JSON from Wikidata", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EntityDataResponse(Map<String, Entity> entities) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Entity(String id, Map<String, Label> labels, Map<String, List<Claim>> claims) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Label(String language, String value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Claim(Snak mainsnak) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Snak(String snaktype, DataValue datavalue) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DataValue(Object value, String type) {
    }
}