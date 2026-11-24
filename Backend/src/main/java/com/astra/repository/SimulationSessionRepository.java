package com.astra.repository;

import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SimulationSessionRepository extends JpaRepository<SimulationSession, UUID> {

    Optional<SimulationSession> findFirstByUser_IdAndStatusInOrderByUpdatedAtDesc(
            UUID userId,
            Collection<SimulationStatus> statuses
    );

    List<SimulationSession> findByUser_Id(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<SimulationSession> findWithUserById(UUID id);
}