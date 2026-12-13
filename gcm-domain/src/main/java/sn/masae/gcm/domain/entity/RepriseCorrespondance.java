package sn.masae.gcm.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Compte de la nomenclature retenu pour une désignation lors d'une reprise, proposé aux reprises suivantes. */
@Getter @Setter @NoArgsConstructor
@Entity @Table(name = "reprise_correspondance")
public class RepriseCorrespondance extends BaseEntity {
    @Column(name = "designation_normalisee", nullable = false, unique = true, length = 255)
    private String designationNormalisee;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "compte_id")
    private CompteNomenclature compte;
}
