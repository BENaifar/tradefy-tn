package tn.esprit.pi5eme.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PasswordResetLinkResponse {
    private String email;
    private String token;
    private String resetUrl;
    private long expiresInMinutes;
}
