package tn.esprit.pi5eme.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "actuarial_simulations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActuarialSimulation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private InsuranceProduct product;

    /** Profil de l'assuré tel qu'envoyé (JSON). */
    @Column(name = "inputs_json", nullable = false, columnDefinition = "TEXT")
    private String inputsJson;

    @Column(nullable = false)
    private double frequenceAnnuelle;

    @Column(nullable = false)
    private double probabiliteSinistre;

    @Column(nullable = false)
    private double coutParSinistre;

    @Column(nullable = false)
    private double primePure;

    @Column(nullable = false)
    private double primeCommerciale;

    @Column(nullable = false)
    private double tarifReference;

    @Column(nullable = false)
    private double marge;

    @Column(nullable = false)
    private double chargement;

    /** Stratégie tarifaire choisie (null pour les simulations antérieures = NEUTRE). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private StrategieTarifaire strategie;

    @Column(nullable = false, length = 10)
    private String devise;

    /** Version du modèle ML utilisée (traçabilité). */
    @Column(nullable = false, length = 60)
    private String modelVersion;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
