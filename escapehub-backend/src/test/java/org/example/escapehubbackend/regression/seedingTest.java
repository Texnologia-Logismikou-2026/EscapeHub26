package org.example.escapehubbackend.regression;

import org.example.escapehubbackend.mission.MissionDefinitionLoader;
import org.example.escapehubbackend.mission.MissionDefinition;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")

public class seedingTest {
    @Autowired
    private MissionDefinitionLoader loader;

    @Disabled                                   //until mission 2 merged
    @Test
    void shouldLoadMission2Definition() {

        MissionDefinition mission = loader
                .findByCode("verne-cipher-vault")
                .orElseThrow(() ->
                        new AssertionError("Mission 2 definition was not loaded"));

        assertEquals(2L, mission.missionId());
        assertEquals(
                "verne-cipher-vault",
                mission.code()
        );

        assertNotNull(mission.paths());
        assertEquals(4, mission.paths().size());

        assertNotNull(mission.puzzles());
        assertEquals(4, mission.puzzles().size());
    }
    @Disabled               //until mission 2 merged
    @Test
    void shouldFindMission2ById() {

        MissionDefinition mission = loader
                .findByMissionId(2L)
                .orElseThrow();

        assertEquals(
                "verne-cipher-vault",
                mission.code()
        );
    }
    @Disabled               //until mission 2 merged
    @Test
    void shouldLoadDefaultUnlockedEvidence() {

        List<String> evidence =
                loader.getDefaultUnlockedEvidenceIds(
                        "verne-cipher-vault"
                );

        assertTrue(evidence.contains("m2-evidence-1"));
        assertTrue(evidence.contains("m2-evidence-2"));

        assertFalse(evidence.contains("m2-evidence-3"));
        assertFalse(evidence.contains("m2-evidence-4"));
        assertFalse(evidence.contains("m2-evidence-5"));
    }
    @Disabled               //until mission 2 merged
    @Test
    void shouldReturnAllLoadedMissions() {

        List<MissionDefinition> missions = loader.findAll();

        assertFalse(missions.isEmpty());

        assertTrue(
                missions.stream().anyMatch(
                        mission -> mission.missionId().equals(2L)
                )
        );
    }

    @Test
    void shouldReturnEmptyEvidenceForUnknownMission() {

        List<String> evidence =
                loader.getDefaultUnlockedEvidenceIds(
                        "unknown-mission"
                );

        assertTrue(evidence.isEmpty());
    }
}
