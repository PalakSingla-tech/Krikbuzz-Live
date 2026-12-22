package com.krikbuzz.repository;

import com.krikbuzz.entity.MatchState;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MatchStateRepository extends JpaRepository<MatchState, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ms from MatchState ms where ms.matchId = :matchId")
    Optional<MatchState> findForUpdate(@Param("matchId") String matchId);
}