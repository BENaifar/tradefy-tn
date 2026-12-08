package tn.esprit.pi5eme.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Actifs adossés aux réserves techniques de l'assureur : la part des réserves (IBNR) investie sur les titres de la
 * salle de marché. Distinct du portefeuille de trading personnel (entity.portfolio.Portfolio, un seul par utilisateur) :
 * les actifs qui couvrent les provisions sont tenus à part. Valorisé aux cours de IMarketDataService.
 */
@Entity
@Table(name = "reserve_investments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReserveInvestment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Provisionnement dont vient le montant (null si le montant a été saisi à la main). */
    private Long reserveSimulationId;

    /** Montant investi, en euros (devise de l'assureur). */
    @Column(nullable = false)
    private double montantEur;

    /** Taux fixe EUR -> TND (les cours de la salle sont en dinars). */
    @Column(nullable = false)
    private double tauxChange;

    @Column(nullable = false)
    private double montantTnd;

    /** Frais d'achat payés, en TND (même taux que le trading : app.portfolio.fee-rate). */
    @Column(nullable = false)
    private double fraisTnd;

    /** Cash non investi (arrondi aux titres entiers), en TND. */
    @Column(nullable = false)
    private double cashResiduelTnd;

    /** Lignes : [{ticker, nom, poids, quantite, prixEntree}]. */
    @Column(name = "lignes_json", nullable = false, columnDefinition = "LONGTEXT")
    private String lignesJson;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
