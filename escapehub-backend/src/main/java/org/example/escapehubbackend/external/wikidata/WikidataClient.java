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
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WikidataClient {

    static final String BASE_URL = "https://www.wikidata.org/wiki/Special:EntityData/";
    static final String PLACE_OF_BIRTH = "P19";
    static final String FATHER = "P22";
    static final String MOTHER = "P25";
    static final String SPOUSE = "P26";
    static final String COUNTRY_OF_CITIZENSHIP = "P27";
    static final String DATE_OF_BIRTH = "P569";
    static final String DATE_OF_DEATH = "P570";
    static final String NOTABLE_WORK = "P800";

    private static final Pattern QID = Pattern.compile("Q\\d+");
    private static final Pattern YEAR_PATTERN = Pattern.compile("(\\d{4})");
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private final ExternalHttpClient http;
    private final SnapshotStore snapshots;
    private final Map<String, Entity> entityCache = new ConcurrentHashMap<>();
    private final Map<String, String> labelCache = new ConcurrentHashMap<>();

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
        return resolveLinkedEntityLabel(wikidataId, PLACE_OF_BIRTH);
    }

    /**
     * Resolves Wikidata property P27 (country of citizenship) to its human-readable label (e.g. "France").
     */
    public Optional<String> getCountryOfCitizenshipName(String wikidataId) {
        return resolveLinkedEntityLabel(wikidataId, COUNTRY_OF_CITIZENSHIP);
    }

    /**
     * Resolves Wikidata property P800 (notable work) to its human-readable label.
     */
    public Optional<String> getNotableWorkName(String wikidataId) {
        return resolveLinkedEntityLabel(wikidataId, NOTABLE_WORK);
    }

    /**
     * Extracts the 4-digit birth year from Wikidata property P569 (date of birth).
     */
    public Optional<Integer> getBirthYear(String wikidataId) {
        return extractYearProperty(wikidataId, DATE_OF_BIRTH);
    }

    /**
     * Extracts the 4-digit death year from Wikidata property P570 (date of death).
     */
    public Optional<Integer> getDeathYear(String wikidataId) {
        return extractYearProperty(wikidataId, DATE_OF_DEATH);
    }

    /**
     * Safe fallback wrapper around getPerson that never throws ExternalApiException.
     */
    public Optional<PersonInfo> findPersonSafely(String wikidataId) {
        try {
            return Optional.of(getPerson(wikidataId));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    public int getEntityCacheSize() {
        return entityCache.size();
    }

    public void clearCache() {
        entityCache.clear();
        labelCache.clear();
    }

    private Optional<String> resolveLinkedEntityLabel(String wikidataId, String property) {
        if (wikidataId == null || !QID.matcher(wikidataId).matches()) {
            return Optional.empty();
        }
        String cacheKey = wikidataId + ":" + property;
        String cachedLabel = labelCache.get(cacheKey);
        if (cachedLabel != null) {
            return Optional.of(cachedLabel);
        }

        Entity entity = fetchEntity(wikidataId);
        List<String> linkedIds = relatedIds(entity, property);
        if (linkedIds.isEmpty()) {
            return Optional.empty();
        }
        String linkedQid = linkedIds.get(0);
        if (!QID.matcher(linkedQid).matches()) {
            return Optional.empty();
        }
        Entity linkedEntity = fetchEntity(linkedQid);
        String resolved = label(linkedEntity);
        if (resolved != null && !resolved.isBlank()) {
            labelCache.put(cacheKey, resolved);
        }
        return Optional.ofNullable(resolved);
    }

    private Optional<Integer> extractYearProperty(String wikidataId, String property) {
        if (wikidataId == null || !QID.matcher(wikidataId).matches()) {
            return Optional.empty();
        }
        Entity entity = fetchEntity(wikidataId);
        if (entity.claims() == null) {
            return Optional.empty();
        }
        List<Claim> claims = entity.claims().getOrDefault(property, List.of());
        for (Claim claim : claims) {
            if (claim == null || claim.mainsnak() == null || claim.mainsnak().datavalue() == null) {
                continue;
            }
            Object rawValue = claim.mainsnak().datavalue().value();
            if (rawValue instanceof Map<?, ?> valueMap) {
                Object timeObj = valueMap.get("time");
                if (timeObj instanceof String timeStr) {
                    Matcher matcher = YEAR_PATTERN.matcher(timeStr);
                    if (matcher.find()) {
                        return Optional.of(Integer.parseInt(matcher.group(1)));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private Entity fetchEntity(String wikidataId) {
        if (wikidataId == null || !QID.matcher(wikidataId).matches()) {
            throw new ExternalApiException(ExternalApiException.Reason.INVALID_INPUT,
                    "Invalid Wikidata id: " + wikidataId);
        }
        Entity cached = entityCache.get(wikidataId);
        if (cached != null) {
            return cached;
        }

        String json = snapshots.find("wikidata/" + wikidataId)
                .orElseGet(() -> http.get(URI.create(BASE_URL + wikidataId + ".json")));

        EntityDataResponse response = parse(json);
        if (response.entities() == null || response.entities().isEmpty()) {
            throw new ExternalApiException(ExternalApiException.Reason.INVALID_RESPONSE,
                    "No entity in Wikidata response for " + wikidataId);
        }
        Entity entity = response.entities().values().iterator().next();
        entityCache.put(wikidataId, entity);
        return entity;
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