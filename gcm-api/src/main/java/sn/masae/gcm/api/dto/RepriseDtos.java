package sn.masae.gcm.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.masae.gcm.api.reprise.RepriseLecteur;
import sn.masae.gcm.domain.entity.RepriseEtat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** DTOs de la reprise des états antérieurs à la plateforme. */
public final class RepriseDtos {

    private RepriseDtos() {
    }

    public record RepriseDto(Long id, Long structureId, String structureCode, String nomFichier, long taille, RepriseEtat.Statut statut,
                             Instant dateImport, String importePar, Long mouvementId, String mouvementNumero, Integer nbArticles,
                             BigDecimal montantTotal, List<RepriseLecteur.TableauDetecte> tableaux) {
        public static RepriseDto of(RepriseEtat r, List<RepriseLecteur.TableauDetecte> tableaux) {
            return new RepriseDto(r.getId(), r.getStructure().getId(), r.getStructure().getCode(), r.getNomFichier(), r.getTaille(), r.getStatut(),
                    r.getCreatedAt(), r.getCreatedBy(), r.getMouvement() == null ? null : r.getMouvement().getId(),
                    r.getMouvement() == null ? null : r.getMouvement().getNumero(), r.getNbArticles(), r.getMontantTotal(), tableaux);
        }
    }

    /** Paramètres de lecture choisis à l'écran ; {@code comptes} associe la clé d'un article au compte retenu. */
    public record RepriseConfig(@NotNull LocalDate dateReprise, @NotEmpty @Size(max = 50) List<RepriseLecteur.Tableau> tableaux, Map<String, Long> comptes) {
    }

    public record ArticleDto(String cle, String designation, String identifiant, BigDecimal prixUnitaire, BigDecimal quantiteEntree,
                             BigDecimal quantiteSortie, BigDecimal reste, BigDecimal montantReste, String origine, LocalDate dateAcquisition,
                             Long compteId, String sourceCompte) {
    }

    public record ApercuDto(List<ArticleDto> articles, List<RepriseLecteur.Anomalie> anomalies, int lignesEntree, int lignesSortie,
                            BigDecimal montantEntrees, BigDecimal montantSorties, BigDecimal montantReste, long articlesSansCompte) {
    }
}
