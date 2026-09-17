package com.astra.demo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.astra.demo.model.Satellite;

@Repository
public interface SatelliteRepository extends JpaRepository<Satellite, Long> {
}