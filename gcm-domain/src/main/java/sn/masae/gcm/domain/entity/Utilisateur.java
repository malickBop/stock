package sn.masae.gcm.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Compte utilisateur de la plateforme ; le périmètre est la structure de rattachement et ses descendantes. */
@Getter @Setter @NoArgsConstructor
@Entity @Table(name = "utilisateur")
public class Utilisateur extends BaseEntity {
    @Column(nullable = false, unique = true, length = 100)
    private String login;
    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;
    @Column(name = "nom_complet", nullable = false, length = 200)
    private String nomComplet;
    @Column(length = 150)
    private String email;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "structure_id")
    private Structure structure;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "acteur_id")
    private Acteur acteur;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "utilisateur_role", joinColumns = @JoinColumn(name = "utilisateur_id"))
    @Enumerated(EnumType.STRING) @Column(name = "role", nullable = false, length = 40)
    private Set<Role> roles = new HashSet<>();
    @Column(nullable = false)
    private boolean actif = true;
    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;
    /** Incrémentée à la déconnexion et au changement de mot de passe : les jetons d'une version antérieure sont refusés. */
    @Column(name = "version_jeton", nullable = false)
    private int versionJeton;
    /** Mot de passe initial ou réinitialisé par l'administrateur, à changer avant toute autre action. */
    @Column(name = "mot_de_passe_a_changer", nullable = false)
    private boolean motDePasseAChanger;
}
