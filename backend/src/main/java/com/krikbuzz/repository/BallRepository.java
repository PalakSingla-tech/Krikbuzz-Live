package com.krikbuzz.repository;

import com.krikbuzz.entity.Ball;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface BallRepository extends JpaRepository<Ball, Long> {
    List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, long since);
    List<Ball> findByMatchIdAndMatchRunAndInningsOrderBySeqAsc(String matchId, int matchRun, int innings);
    boolean existsByMatchIdAndMatchRunAndInningsAndOverNumber(String matchId, int matchRun, int innings, int overNumber);
    List<Ball> findByMatchIdAndMatchRunAndInningsAndOverNumber(
            String matchId, int matchRun, int innings, int overNumber);
    List<Ball> findByMatchIdAndMatchRunOrderBySeqAsc(String matchId, int matchRun);

    @Modifying
    @Query(
            "update Ball b set b.commentary = :commentary where b.matchId = :matchId and b.seq = :seq")
    int updateCommentary(
            @org.springframework.data.repository.query.Param("matchId") String matchId,
            @org.springframework.data.repository.query.Param("seq") long seq,
            @org.springframework.data.repository.query.Param("commentary") String commentary);
}