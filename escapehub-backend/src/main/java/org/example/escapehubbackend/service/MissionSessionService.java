
package org.example.escapehubbackend.service;

import org.example.escapehubbackend.dto.MissionSessionResponse;
import org.example.escapehubbackend.dto.StartSessionRequest;
import org.example.escapehubbackend.model.MissionSession;
import org.example.escapehubbackend.model.SessionStatus;
import org.example.escapehubbackend.repository.MissionSessionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MissionSessionService {

    private final MissionSessionRepository missionSessionRepository;

    public MissionSessionService(
            MissionSessionRepository missionSessionRepository
    ) {
        this.missionSessionRepository = missionSessionRepository;
    }

    /**
     * Starts a new session or resumes the latest
     * in-progress session for the selected team and mission.
     */
    @Transactional
    public MissionSessionResponse startOrResumeSession(
            StartSessionRequest request
    ) {
        if (request == null
                || request.getTeamId() == null
                || request.getMissionId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "teamId and missionId are required"
            );
        }

        MissionSession session = missionSessionRepository
                .findFirstByTeamIdAndMissionIdAndStatusOrderByStartedAtDesc(
                        request.getTeamId(),
                        request.getMissionId(),
                        SessionStatus.IN_PROGRESS
                )
                .orElseGet(() ->
                        new MissionSession(
                                request.getTeamId(),
                                request.getMissionId()
                        )
                );

        MissionSession saved =
                missionSessionRepository.save(session);

        return MissionSessionResponse.fromEntity(saved);
    }

    /**
     * Retrieves an existing mission session.
     */
    @Transactional(readOnly = true)
    public MissionSessionResponse getSession(Long sessionId) {

        MissionSession session =
                missionSessionRepository.findById(sessionId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "MissionSession not found with id: "
                                                + sessionId
                                )
                        );

        return MissionSessionResponse.fromEntity(session);
    }

    /**
     * Deletes a mission session.
     * Used by the frontend for Abandon and Restart.
     */
    @Transactional
    public void deleteSession(Long sessionId) {

        MissionSession session =
                missionSessionRepository.findById(sessionId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "MissionSession not found with id: "
                                                + sessionId
                                )
                        );

        missionSessionRepository.delete(session);
    }
}
