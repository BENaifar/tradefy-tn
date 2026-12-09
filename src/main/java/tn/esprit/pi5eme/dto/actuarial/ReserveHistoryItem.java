package tn.esprit.pi5eme.dto.actuarial;

import java.time.LocalDateTime;

public record ReserveHistoryItem(
        Long id,
        LocalDateTime createdAt,
        String methode,
        double reserveTotale,
        Double erreurTypeTotale
) {
}
