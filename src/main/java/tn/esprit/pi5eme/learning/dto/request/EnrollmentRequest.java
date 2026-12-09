package tn.esprit.pi5eme.learning.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EnrollmentRequest {

    @NotNull(message = "The path ID (pathId) is required")
    private Long pathId;
}

