package com.krikbuzz.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "balls")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Ball {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false, length = 50)
    private String matchId;

    @Column(name = "match_run", nullable = false)
    @Builder.Default
    private int matchRun = 1;

    @Column(nullable = false)
    private long seq;

    @Column(nullable = false)
    private int innings;

    @Column(name = "over_number", nullable = false)
    private int overNumber;

    @Column(name = "ball_in_over", nullable = false)
    private int ballInOver;

    @Column(nullable = false, length = 100)
    private String batsman;

    @Column(nullable = false, length = 100)
    private String bowler;

    @Column(nullable = false)
    @Builder.Default
    private int runs = 0;

    @Column(name = "is_legal", nullable = false)
    @Builder.Default
    private boolean legal = true;

    @Column(name = "extra_type", length = 20)
    private String extraType;

    @Column(name = "is_wicket", nullable = false)
    @Builder.Default
    private boolean wicket = false;

    @Column(name = "wicket_type", length = 50)
    private String wicketType;

    @Column(columnDefinition = "text")
    private String commentary;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

}