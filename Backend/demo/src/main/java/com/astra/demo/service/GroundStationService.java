package com.astra.demo.service;

import com.astra.demo.model.GroundStation;
import com.astra.demo.repository.GroundStationRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class GroundStationService {

    private final GroundStationRepository groundStationRepository;

    public GroundStationService(GroundStationRepository groundStationRepository) {
        this.groundStationRepository = groundStationRepository;
    }

    public List<GroundStation> getAllGroundStations() {
        return groundStationRepository.findAll();
    }

    public Optional<GroundStation> getGroundStationById(Long id) {
        return groundStationRepository.findById(id);
    }

    public GroundStation createGroundStation(GroundStation groundStation) {
        return groundStationRepository.save(groundStation);
    }

    public Optional<GroundStation> updateGroundStation(
            Long id,
            GroundStation updatedGroundStation) {

        return groundStationRepository.findById(id)
                .map(groundStation -> {

                    groundStation.setName(updatedGroundStation.getName());
                    groundStation.setLatitude(updatedGroundStation.getLatitude());
                    groundStation.setLongitude(updatedGroundStation.getLongitude());
                    groundStation.setAltitude(updatedGroundStation.getAltitude());

                    return groundStationRepository.save(groundStation);
                });
    }

    public boolean deleteGroundStation(Long id) {

        if (!groundStationRepository.existsById(id)) {
            return false;
        }

        groundStationRepository.deleteById(id);

        return true;
    }
}