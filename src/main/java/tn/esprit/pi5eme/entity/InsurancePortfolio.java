package tn.esprit.pi5eme.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Portefeuille d'assurance simulé (résumé + segments). Distinct du portefeuille de trading (entity.portfolio.Portfolio).
 * Les contrats ne sont pas stockés (jusqu'à 5 000 lignes) : la graine permet de les régénérer à l'identique.
 */
@Entity
@Table(name = "insurance_portfolios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InsurancePortfolio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private InsuranceProduct product;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(nullable = false)
    private int nbContrats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StrategieTarifaire strategie;

    @Column(nullable = false)
    private double chargement;

    /** Prime facturée : GRILLE ou MODELE (null pour les portefeuilles antérieurs = GRILLE). */
    @Column(length = 10)
    private String tarification;

    @Column(nullable = false)
    private double ratioFrais;

    @Column(nullable = false)
    private long graine;

    @Column(nullable = false)
    private double primesFacturees;

    @Column(nullable = false)
    private double primePureAttendue;

    @Column(nullable = false)
    private double sinistresSimules;

    @Column(nullable = false)
    private double lossRatio;

    @Column(nullable = false)
    private double combinedRatio;

    @Column(nullable = false)
    private double margeTechnique;

    @Column(nullable = false)
    private int nbSousTarifes;

    @Column(nullable = false, length = 10)
    private String devise;

    /** Version du modèle ML utilisée (traçabilité). */
    @Column(nullable = false, length = 60)
    private String modelVersion;

    /** Résultat complet renvoyé par le service ML (totaux, segments, contrats à surveiller). */
    @Column(name = "result_json", nullable = false, columnDefinition = "LONGTEXT")
    private String resultJson;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
