package com.krikbuzz.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "innings_summaries")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class InningsSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false, length = 50)
    private String matchId;

    @Column(name = "match_run", nullable = false)
    @Builder.Default
    private int matchRun = 1;

    @Column(nullable = false)
    private int innings;

    @Column(nullable = false, columnDefinition = "text")
    private String summary;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}