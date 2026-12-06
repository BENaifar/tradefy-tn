package tn.esprit.pi5eme.learning.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.util.List;

public class VoiceCopilotDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VoiceCopilotRequest {
        @NotBlank(message = "Le message ou transcription vocale ne peut être vide")
        private String message;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VoiceCopilotResponse {
        @JsonProperty("spoken_response")
        private String spokenResponse;

        @JsonProperty("display_text")
        private String displayText;

        @JsonProperty("has_chart")
        private boolean hasChart;

        @JsonProperty("chart_config")
        private ChartConfig chartConfig;

        @JsonProperty("trader_persona")
        private String traderPersona;

        @JsonProperty("fallback_used")
        private boolean fallbackUsed;

        @JsonProperty("ai_mode")
        private String aiMode;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChartConfig {
        private String type; // bar, line, pie, doughnut
        private String title;
        private List<String> labels;
        private List<ChartDataset> datasets;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChartDataset {
        private String label;
        private List<Double> data;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SimulatorCoachRequest {
        private String action; // BRIEFING, EXPLAIN_CHART, ASK
        private String asset;
        private Double currentPrice;
        private Integer stepIndex;
        private Integer totalSteps;
        private String situation;
        private String userQuestion;
        private String scenarioCode;
        private String playerRole; // TRADER, RISK_MANAGER, ANALYST, STRATEGIST, SOLO
        private Boolean competitionMode;
        private Double capital;
        private Double initialCapital;
        private Double riskScore;
        private Double pnl;
        private String learnerDecision;
        private String decisionOutcome;
        private String chartSummary;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SimulatorCoachResponse {
        @JsonProperty("spoken_response")
        private String spokenResponse;

        @JsonProperty("display_text")
        private String displayText;

        @JsonProperty("action")
        private String action;

        @JsonProperty("highlight_sequence")
        private List<HighlightStep> highlightSequence;

        @JsonProperty("is_demo_mode")
        private boolean isDemoMode;

        @JsonProperty("fallback_used")
        private boolean fallbackUsed;

        @JsonProperty("ai_mode")
        private String aiMode;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class HighlightStep {
        private String target; // RESISTANCE, SUPPORT, BREAKOUT, PULLBACK, CURRENT_PRICE, REJECTION
        private String label;
        private Integer durationMs;
    }
}