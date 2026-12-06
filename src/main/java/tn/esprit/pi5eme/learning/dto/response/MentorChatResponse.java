package tn.esprit.pi5eme.learning.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MentorChatResponse {

    private String userMessage;
    private String mentorReply;
    private String traderPersona;
    private LocalDateTime timestamp;
    private String intent;
    private String aiMode; // "GEMINI_MULTI_TURN" | "LOCAL_FALLBACK"
    private boolean fallbackUsed;
    private List<String> suggestedFollowUps;
}
