package tn.esprit.pi5eme.learning.dto.response;

import lombok.Builder;
import lombok.Value;

@Value @Builder
public class PracticalExerciseResponse {
    String exerciseCode;
    boolean correct;
    boolean alreadyCompleted;
    int xpAwarded;
    int totalXp;
    String feedback;
    String explanation;
}
