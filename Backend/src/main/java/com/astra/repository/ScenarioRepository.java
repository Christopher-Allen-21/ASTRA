package com.astra.repository;

import com.astra.model.Scenario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScenarioRepository extends JpaRepository<Scenario, Long> {

    boolean existsByLaunchSiteId(Long launchSiteId);
}
