package com.krikbuzz.repository;

import com.krikbuzz.entity.Prediction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PredictionRepository extends JpaRepository<Prediction, Long> {

    boolean existsByMatchIdAndMatchRunAndUserIdAndInningsAndOverNumber(
            String matchId, int matchRun, UUID userId, int innings, int overNumber);

    List<Prediction> findByMatchIdAndMatchRunAndInningsAndOverNumberAndScoredFalse(
            String matchId, int matchRun, int innings, int overNumber);

    List<Prediction> findByMatchIdAndMatchRunAndUserIdOrderByInningsDescOverNumberDesc(
            String matchId, int matchRun, UUID userId);

    interface LeaderboardRow {
        UUID getUserId();
        String getName();
        long getPoints();
        long getExactHits();
        long getPredictionsCount();
    }

    @Query(value = """
            select
                u.id as userId,
                u.name as name,
                coalesce(sum(p.points_awarded), 0) as points,
                coalesce(sum(case when p.points_awarded = 10 then 1 else 0 end), 0) as exactHits,
                count(p.id) as predictionsCount
            from users u
            left join predictions p on p.user_id = u.id and p.match_id = :matchId
            where u.role = 'FAN' or p.id is not null
            group by u.id, u.name
            order by points desc, exactHits desc, u.name asc
            """, nativeQuery = true)
    List<LeaderboardRow> findLeaderboard(@Param("matchId") String matchId);
}