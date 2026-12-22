package com.krikbuzz.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "matches")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Match {

    @Id
    @Column(length = 50)
    private String id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "team_a", nullable = false, length = 50)
    private String teamA;

    @Column(name = "team_b", nullable = false, length = 50)
    private String teamB;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "LIVE";

    @Column(name = "total_overs", nullable = false)
    @Builder.Default
    private int totalOvers = 20;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}