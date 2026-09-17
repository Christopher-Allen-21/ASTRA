package com.astra.demo.repository;

import com.astra.demo.model.GroundStation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GroundStationRepository extends JpaRepository<GroundStation, Long> {
}