package com.astra.controller;

import com.astra.dto.ContactStatusDTO;
import com.astra.service.PassPredictionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/contacts")
public class ContactWindowController {

    private final PassPredictionService passPredictionService;

    public ContactWindowController(PassPredictionService passPredictionService) {
        this.passPredictionService = passPredictionService;
    }

    @GetMapping("/status")
    public ResponseEntity<ContactStatusDTO> getContactStatus(
            @RequestParam Long satelliteId,
            @RequestParam Long groundStationId) {
        
        ContactStatusDTO status = passPredictionService.getContactStatus(satelliteId, groundStationId);
        return ResponseEntity.ok(status);
    }
}