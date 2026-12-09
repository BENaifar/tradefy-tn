package tn.esprit.pi5eme.learning.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class MentorChatRequest {

    @NotBlank(message = "The message cannot be empty")
    @Size(max = 1500, message = "The message must not exceed 1500 characters")
    private String message;

    private List<ChatHistoryTurn> history;
    private String activeTab;
    private String currentTopic;
    private String currentAsset;
    private Double currentPrice;

    public MentorChatRequest(String message) {
        this.message = message;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatHistoryTurn {
        private String sender; // "user" | "mentor"
        private String text;
    }
}
