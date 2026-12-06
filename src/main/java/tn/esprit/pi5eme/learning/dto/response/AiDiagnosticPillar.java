package tn.esprit.pi5eme.learning.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiDiagnosticPillar {
    private SkillCategory skillCategory;
    private String label;
    private BigDecimal score;
    private String statusLevel;     // "MAÎTRISÉ", "EN_PROGRESSION", "CRITIQUE"
    private String diagnosticComment;
}
