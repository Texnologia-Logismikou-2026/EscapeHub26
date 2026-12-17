package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.mission.MissionDefinition;
import org.example.escapehubbackend.mission.MissionDefinitionLoader;
import org.example.escapehubbackend.model.Mission;
import org.example.escapehubbackend.repository.MissionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/missions")
public class MissionController {

    private final MissionRepository missionRepository;
    private final MissionDefinitionLoader definitionLoader;

    @Autowired
    public MissionController(MissionRepository missionRepository, MissionDefinitionLoader definitionLoader) {
        this.missionRepository = missionRepository;
        this.definitionLoader = definitionLoader;
    }

    public MissionController(MissionRepository missionRepository) {
        this(missionRepository, null);
    }

    @GetMapping
    public List<Mission> getAllMissions() {
        List<Mission> missions = missionRepository.findAll();
        missions.forEach(this::enrichMission);
        return missions;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Mission> getMissionById(@PathVariable Long id) {
        return missionRepository.findById(id)
                .map(mission -> {
                    enrichMission(mission);
                    return ResponseEntity.ok(mission);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public Mission createMission(@RequestBody Mission mission) {
        Mission saved = missionRepository.save(mission);
        enrichMission(saved);
        return saved;
    }

    private void enrichMission(Mission mission) {
        if (definitionLoader == null || mission == null || mission.getTitle() == null) {
            return;
        }
        MissionDefinition def = definitionLoader.findAll().stream()
                .filter(d -> mission.getTitle().equals(d.title()))
                .findFirst()
                .orElse(null);
        if (def != null) {
            mission.setCode(def.code());
            mission.setCategory(def.category());
            mission.setMinPlayers(def.minPlayers());
            mission.setMaxPlayers(def.maxPlayers());
        }
    }
}