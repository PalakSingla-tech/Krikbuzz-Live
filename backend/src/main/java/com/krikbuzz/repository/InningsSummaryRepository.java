package com.krikbuzz.repository;

import com.krikbuzz.entity.InningsSummary;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InningsSummaryRepository extends JpaRepository<InningsSummary, Long> {
    boolean existsByMatchIdAndMatchRunAndInnings(String matchId, int matchRun, int innings);
    Optional<InningsSummary> findTopByMatchIdOrderByCreatedAtDescIdDesc(String matchId);
}