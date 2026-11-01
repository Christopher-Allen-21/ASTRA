package com.astra.repository;
import com.astra.model.MissionRun;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MissionRunRepository extends JpaRepository<MissionRun, Long> {

    Optional<MissionRun> findBySatelliteId(Long satelliteId);

    void deleteBySatelliteId(Long satelliteId);

    boolean existsByScenarioId(Long scenarioId);
}
