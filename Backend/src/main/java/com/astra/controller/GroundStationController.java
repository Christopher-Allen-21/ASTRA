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


    @GetMapping("/{id}/upcoming-windows")
    public ResponseEntity<List<ContactWindow>> getUpcomingWindows(@PathVariable Long id) {
        return groundStationService.getGroundStationById(id)
                .map(station -> ResponseEntity.ok(contactService.getNextContactWindows(station)))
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