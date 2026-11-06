package com.astra.repository;

import com.astra.model.GroundStation;
import com.astra.model.SimulationSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface GroundStationRepository extends JpaRepository<GroundStation, Long> {

    List<GroundStation> findByNameIgnoreCase(String name);

    @Query("""
            SELECT station FROM GroundStation station
            WHERE (:userId IS NOT NULL AND station.simulationSession.user.id = :userId)
               OR (:simulationSessionId IS NOT NULL AND station.simulationSession.id = :simulationSessionId)
            """)
    List<GroundStation> findByUserIdOrSimulationSessionId(
            @Param("userId") UUID userId,
            @Param("simulationSessionId") UUID simulationSessionId);

    List<GroundStation> findBySimulationSession_Id(UUID sessionId);

    List<GroundStation> findBySimulationSessionId(UUID sessionId);

    List<GroundStation> findBySimulationSessionIsNull();

    List<GroundStation> findBySimulationSession(SimulationSession simulationSession);
}