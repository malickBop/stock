package sn.masae.gcm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Document de vérification présenté lors d'une réception (facture, bon de livraison, marché, bon de commande…). */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Embeddable
public class DocumentVerification {
    @Column(nullable = false, length = 255)
    private String libelle;
    @Column(length = 255)
    private String reference;
}
