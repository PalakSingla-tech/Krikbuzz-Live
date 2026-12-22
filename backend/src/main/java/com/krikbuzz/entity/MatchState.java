package com.krikbuzz.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "match_state")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MatchState {

    @Id
    @Column(name = "match_id", length = 50)
    private String matchId;

    @Column(name = "match_run", nullable = false)
    @Builder.Default
    private int matchRun = 1;

    @Column(nullable = false)
    @Builder.Default
    private int innings = 1;

    @Column(nullable = false)
    @Builder.Default
    private int runs = 0;

    @Column(nullable = false)
    @Builder.Default
    private int wickets = 0;

    @Column(name = "legal_balls", nullable = false)
    @Builder.Default
    private int legalBalls = 0;

    @Column(name = "last_seq", nullable = false)
    @Builder.Default
    private long lastSeq = 0;

    private Integer target;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}