package com.krikbuzz.mapper;

import com.krikbuzz.entity.Prediction;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class PredictionMapper {
    public Prediction toEntity(String matchId, int matchRun, UUID userId, int innings, int nextOver, String bucket) {
        return Prediction.builder()
                .matchId(matchId)
                .matchRun(matchRun)
                .userId(userId)
                .innings(innings)
                .overNumber(nextOver)
                .bucket(bucket)
                .build();
    }
}
