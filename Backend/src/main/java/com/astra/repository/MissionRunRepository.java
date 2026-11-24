package com.astra.repository;

import com.astra.dto.LeaderboardRowResponse;
import com.astra.model.MissionRun;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MissionRunRepository extends JpaRepository<MissionRun, Long> {

    Optional<MissionRun> findBySatelliteId(Long satelliteId);
    Optional<MissionRun> findBySatelliteIdAndUser_Username(Long satelliteId, String username);
    Optional<MissionRun> findBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
    boolean existsBySatelliteIdAndUser_Username(Long satelliteId, String username);
    boolean existsBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
    void deleteBySatelliteId(Long satelliteId);
    List<MissionRun> findByUser_Id(UUID userId);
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
        where mr.user.guest is null or mr.user.guest = false
        group by mr.user.username
        order by coalesce(sum(mr.score), 0.0) desc,
                sum(case when mr.status = 'COMPLETED' then 1 else 0 end) desc,
                mr.user.username asc
    """)
    List<LeaderboardRowResponse> aggregateLeaderboard(Pageable pageable);

    // Same ranking, limited to runs of one scenario
    @Query("""
        select new com.astra.dto.LeaderboardRowResponse(
            mr.user.username,
            coalesce(sum(mr.score), 0.0),
            sum(case when mr.status = 'COMPLETED' then 1 else 0 end),
            sum(case when mr.status = 'FAILED' then 1 else 0 end),
            min(case when mr.status = 'COMPLETED' then mr.elapsedSeconds else null end)
        )
        from MissionRun mr
        where mr.scenario.id = :scenarioId
          and (mr.user.guest is null or mr.user.guest = false)
        group by mr.user.username
        order by coalesce(sum(mr.score), 0.0) desc,
                sum(case when mr.status = 'COMPLETED' then 1 else 0 end) desc,
                mr.user.username asc
    """)
    List<LeaderboardRowResponse> aggregateLeaderboardForScenario(@Param("scenarioId") Long scenarioId, Pageable pageable);
}
