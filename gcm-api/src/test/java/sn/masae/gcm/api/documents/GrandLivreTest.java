package sn.masae.gcm.api.documents;

import org.junit.jupiter.api.Test;
import sn.masae.gcm.api.dto.EtatDtos.EcritureDto;
import sn.masae.gcm.common.util.Montants;
import sn.masae.gcm.domain.entity.Bien;
import sn.masae.gcm.domain.entity.CompteNomenclature;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GrandLivreTest {

    @Test
    void uneLigneParMatiereSansMelangerLesArticlesDUnMemeCompte() {
        CompteNomenclature materiel = compte("2-4-1-1-01");
        Bien voiture = bien("INV-1", "Véhicule 4x4", materiel, 2, 15_000_000);
        Bien ordinateur = bien("INV-2", "Ordinateur portable", materiel, 5, 600_000);
        Bien ordinateur2 = bien("INV-3", "ordinateur  portable ", materiel, 3, 600_000);

        List<List<String>> lignes = GenerationService.grandLivreParMatiere(List.of(voiture, ordinateur, ordinateur2), List.of(
                ecriture("INV-1", 2, 0), ecriture("INV-2", 5, 0), ecriture("INV-3", 4, 1)));

        assertThat(lignes).hasSize(2);
        List<String> pc = lignes.stream().filter(l -> l.get(1).equals("Ordinateur portable")).findFirst().orElseThrow();
        List<String> vl = lignes.stream().filter(l -> l.get(1).equals("Véhicule 4x4")).findFirst().orElseThrow();
        assertThat(pc.get(2)).isEqualTo(Montants.quantite(new BigDecimal(9)));
        assertThat(pc.get(3)).isEqualTo(Montants.quantite(BigDecimal.ONE));
        assertThat(pc.get(5)).isEqualTo(Montants.quantite(new BigDecimal(8)));
        assertThat(pc.get(6)).isEqualTo(Montants.fcfa(new BigDecimal(4_800_000)));
        assertThat(vl.get(2)).isEqualTo(Montants.quantite(new BigDecimal(2)));
        assertThat(vl.get(6)).isEqualTo(Montants.fcfa(new BigDecimal(30_000_000)));
    }

    private static CompteNomenclature compte(String numero) {
        CompteNomenclature c = new CompteNomenclature();
        c.setNumeroComplet(numero);
        c.setLibelle("Matériel");
        return c;
    }

    private static Bien bien(String inv, String designation, CompteNomenclature c, int qte, long pu) {
        Bien b = new Bien();
        b.setNumeroInventaire(inv);
        b.setDesignation(designation);
        b.setCompte(c);
        b.setQteService(new BigDecimal(qte));
        b.setPrixUnitaire(new BigDecimal(pu));
        return b;
    }

    private static EcritureDto ecriture(String inv, int entree, int sortie) {
        return new EcritureDto(null, "STR-001", 1L, LocalDate.now(), "2-4-1-1-01", "x", null, inv,
                new BigDecimal(entree), BigDecimal.ZERO, new BigDecimal(sortie), BigDecimal.ZERO);
    }
}
