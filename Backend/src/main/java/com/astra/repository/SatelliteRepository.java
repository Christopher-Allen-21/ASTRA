package com.astra.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

import com.astra.model.Satellite;

@Repository
public interface SatelliteRepository extends JpaRepository<Satellite, Long> {

    @Query("""
            SELECT satellite FROM Satellite satellite
            WHERE (:userId IS NOT NULL AND satellite.simulationSession.user.id = :userId)
               OR (:simulationSessionId IS NOT NULL AND satellite.simulationSession.id = :simulationSessionId)
            """)
    List<Satellite> findByUserIdOrSimulationSessionId(
            @Param("userId") UUID userId,
            @Param("simulationSessionId") UUID simulationSessionId);

    List<Satellite> findBySimulationSession_Id(UUID sessionId);

    List<Satellite> findBySimulationSessionId(UUID sessionId);

    boolean existsByLaunchSiteId(Long launchSiteId);
}