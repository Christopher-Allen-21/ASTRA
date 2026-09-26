package com.astra.controller;

import com.astra.model.GroundStation;
import com.astra.service.GroundStationService;
import com.astra.service.GroundStationContactService;
import com.astra.service.CommunicationSimulationService;
import com.astra.dto.CommunicationSimulationModels.ActiveCommunication;
import com.astra.dto.CommunicationSimulationModels.ContactWindow;
import com.astra.dto.CommunicationSimulationModels.CommunicationSimulationRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ground-stations")
public class GroundStationController {

    private final GroundStationService groundStationService;
    private final GroundStationContactService contactService;
    private final CommunicationSimulationService commService;

    public GroundStationController(GroundStationService groundStationService, GroundStationContactService contactService, CommunicationSimulationService commService) {
        this.groundStationService = groundStationService;
        this.contactService = contactService;
        this.commService = commService;
    }

    @GetMapping
    public List<GroundStation> getAllGroundStations() {
        return groundStationService.getAllGroundStations();
    }

    @GetMapping("/{id}")
    public ResponseEntity<GroundStation> getGroundStationById(
            @PathVariable Long id) {

        return groundStationService.getGroundStationById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/active-communications")
        public ResponseEntity<List<ActiveCommunication>> getActiveCommunications(@PathVariable Long id) {
            return ResponseEntity.ok(contactService.getActiveCommunications(id));
        }

    @PostMapping
    public ResponseEntity<GroundStation> createGroundStation(
            @RequestBody GroundStation groundStation) {

        GroundStation createdGroundStation = groundStationService.createGroundStation(groundStation);

        return ResponseEntity.ok(createdGroundStation);
    }

    @PostMapping("/{id}/upcoming-windows")
        public ResponseEntity<List<ContactWindow>> getUpcomingWindows(
                @PathVariable Long id,
                @RequestBody CommunicationSimulationRequest request) {
            // Override request ground station with the one from path variable
            return groundStationService.getGroundStationById(id)
                .map(station -> {
                    var updatedRequest = new CommunicationSimulationRequest(
                        request.tleLine1(), request.tleLine2(), station, 
                        request.linkBudget(), request.durationSeconds(), request.stepSeconds()
                    );
                    return ResponseEntity.ok(commService.calculateUpcomingWindows(updatedRequest));
                })
                .orElse(ResponseEntity.notFound().build());
        }

    @PutMapping("/{id}")
    public ResponseEntity<GroundStation> updateGroundStation(
            @PathVariable Long id,
            @RequestBody GroundStation groundStation) {

        return groundStationService.updateGroundStation(id, groundStation)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteGroundStation(@PathVariable Long id) {

        if (!groundStationService.deleteGroundStation(id)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }
}