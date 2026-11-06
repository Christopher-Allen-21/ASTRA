package com.astra.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import org.springframework.stereotype.Repository;

import com.astra.model.ContactWindow;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ContactWindowRepository extends JpaRepository<ContactWindow, Long> {

    @Modifying
    @Query("DELETE FROM ContactWindow cw WHERE cw.satellite.simulationSession.id = :sessionId")
    int deleteBySimulationSessionId(@Param("sessionId") UUID sessionId);

    void deleteByLosTimeBefore(java.time.Instant instant);

       @Modifying
       @Query("DELETE FROM ContactWindow cw WHERE cw.satellite.id = :satelliteId")
       int deleteBySatelliteId(@Param("satelliteId") Long satelliteId);

       @Modifying
       @Query("DELETE FROM ContactWindow cw WHERE cw.groundStation.id = :groundStationId")
       int deleteByGroundStationId(@Param("groundStationId") Long groundStationId);

    @Query("SELECT cw FROM ContactWindow cw WHERE cw.satellite.id = :satelliteId " +
           "AND cw.groundStation.id = :groundStationId " +
           "AND :currentTime BETWEEN cw.aosTime AND cw.losTime")
    Optional<ContactWindow> findCurrentContactWindow(
            @Param("satelliteId") Long satelliteId, 
            @Param("groundStationId") Long groundStationId, 
            @Param("currentTime") Instant currentTime);

    @Query("SELECT cw FROM ContactWindow cw WHERE cw.satellite.id = :satelliteId " +
           "AND cw.groundStation.id = :groundStationId " +
           "AND cw.aosTime > :currentTime " +
           "ORDER BY cw.aosTime ASC")
    List<ContactWindow> findUpcomingWindows(
            @Param("satelliteId") Long satelliteId,
            @Param("groundStationId") Long groundStationId,
            @Param("currentTime") Instant currentTime);
}