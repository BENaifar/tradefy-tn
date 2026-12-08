package tn.esprit.pi5eme.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "insurance_products", uniqueConstraints = {
        @UniqueConstraint(columnNames = "nom")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InsuranceProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductType type;

    /** Chargement du produit (frais + marge) : 0.25 = 25 % de la prime pure. */
    @Column(nullable = false)
    private double chargement;

    @Column(nullable = false)
    @Builder.Default
    private boolean actif = true;
}
