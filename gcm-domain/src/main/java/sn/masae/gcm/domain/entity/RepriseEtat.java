package sn.masae.gcm.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Fichier d'états antérieurs à la plateforme (classeur Excel) importé puis intégré à l'existant d'un service. */
@Getter @Setter @NoArgsConstructor
@Entity @Table(name = "reprise_etat")
public class RepriseEtat extends BaseEntity {
    public enum Statut { ANALYSE, INTEGREE }

    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "structure_id")
    private Structure structure;
    @Column(name = "nom_fichier", nullable = false, length = 255)
    private String nomFichier;
    @Column(nullable = false)
    private Long taille;
    @Column(nullable = false, length = 64)
    private String sha256;
    @Column(name = "chemin_stockage", nullable = false, length = 500)
    private String cheminStockage;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private Statut statut = Statut.ANALYSE;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "mouvement_id")
    private Mouvement mouvement;
    @Column(name = "nb_articles")
    private Integer nbArticles;
    @Column(name = "montant_total", precision = 18, scale = 2)
    private BigDecimal montantTotal;
}
