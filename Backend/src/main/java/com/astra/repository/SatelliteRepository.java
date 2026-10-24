package com.astra.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.astra.model.Satellite;

@Repository
public interface SatelliteRepository extends JpaRepository<Satellite, Long> {
    boolean existsByLaunchSiteId(Long launchSiteId);
}