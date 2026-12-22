package com.krikbuzz.repository;

import com.krikbuzz.entity.Ball;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BallRepository extends JpaRepository<Ball, Long> {
    List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, long since);
    List<Ball> findByMatchIdAndMatchRunAndInningsOrderBySeqAsc(String matchId, int matchRun, int innings);
    boolean existsByMatchIdAndMatchRunAndInningsAndOverNumber(String matchId, int matchRun, int innings, int overNumber);
    List<Ball> findByMatchIdAndMatchRunAndInningsAndOverNumber(
            String matchId, int matchRun, int innings, int overNumber);
}