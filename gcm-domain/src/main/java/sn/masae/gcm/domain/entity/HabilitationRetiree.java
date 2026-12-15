package sn.masae.gcm.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import sn.masae.gcm.domain.enums.Role;

/** Opération, état ou modèle réglementaire que l'administrateur a désactivé pour un profil. */
@Getter @Setter @NoArgsConstructor
@Entity @Table(name = "habilitation_retiree")
public class HabilitationRetiree extends BaseEntity {
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 40)
    private Role role;
    @Column(nullable = false, length = 40)
    private String fonctionnalite;

    public HabilitationRetiree(Role role, String fonctionnalite) {
        this.role = role;
        this.fonctionnalite = fonctionnalite;
    }
}
