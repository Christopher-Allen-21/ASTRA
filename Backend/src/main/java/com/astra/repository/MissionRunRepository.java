package com.astra.repository;
import com.astra.model.MissionRun;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MissionRunRepository extends JpaRepository<MissionRun, Long> {

    Optional<MissionRun> findBySatelliteId(Long satelliteId);
    Optional<MissionRun> findBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
    Optional<MissionRun> findBySimulationSession_IdAndUser_Id(UUID sessionId, UUID userId);
    boolean existsBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
    void deleteBySatelliteId(Long satelliteId);
    boolean existsByScenarioId(Long scenarioId);

    @Query("""
        select new com.astra.dto.LeaderboardRowResponse(
            mr.user.username,
            coalesce(sum(mr.score), 0.0),
            sum(case when mr.status = 'COMPLETED' then 1 else 0 end),
            sum(case when mr.status = 'FAILED' then 1 else 0 end),
            min(case when mr.status = 'COMPLETED' then mr.elapsedSeconds else null end)
        )
        from MissionRun mr
        group by mr.user.username
        order by coalesce(sum(mr.score), 0.0) desc,
                sum(case when mr.status = 'COMPLETED' then 1 else 0 end) desc,
                mr.user.username asc
    """)
    List<LeaderboardRowResponse> aggregateLeaderboard(Pageable pageable);
}
