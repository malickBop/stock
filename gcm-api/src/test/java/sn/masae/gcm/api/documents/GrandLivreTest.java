package sn.masae.gcm.api.documents;

import org.junit.jupiter.api.Test;
import sn.masae.gcm.api.dto.EtatDtos.EcritureDto;
import sn.masae.gcm.common.util.Montants;
import sn.masae.gcm.documents.DocumentModele.Champ;
import sn.masae.gcm.documents.DocumentModele.Section;
import sn.masae.gcm.domain.entity.Bien;
import sn.masae.gcm.domain.entity.CompteNomenclature;
import sn.masae.gcm.domain.entity.LigneMouvement;
import sn.masae.gcm.domain.entity.Mouvement;
import sn.masae.gcm.domain.enums.TypeMouvement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GrandLivreTest {

    private static final LocalDate JOUR = LocalDate.of(2026, 3, 10);

    @Test
    void unGrandLivreParMatiereSansMelangerLesArticlesDUnMemeCompte() {
        CompteNomenclature materiel = compte("2-4-1-1-01");
        Bien voiture = bien("INV-1", "Véhicule 4x4", materiel, 2, 15_000_000);
        Bien ordinateur = bien("INV-2", "Ordinateur portable", materiel, 5, 600_000);
        Bien ordinateur2 = bien("INV-3", "ordinateur  portable ", materiel, 3, 600_000);

        List<Section> pages = GenerationService.grandLivreParMatiere(List.of(voiture, ordinateur, ordinateur2), List.of(
                ecriture("INV-1", 2, 0, 15_000_000), ecriture("INV-2", 5, 0, 600_000), ecriture("INV-3", 4, 1, 600_000)),
                List.of(), List.of(), 2026, true);

        assertThat(pages).hasSize(2);
        Section pc = page(pages, "Ordinateur portable");
        Section vl = page(pages, "Véhicule 4x4");
        assertThat(pc.totaux().get(3)).isEqualTo(Montants.quantite(new BigDecimal(9)));
        assertThat(pc.totaux().get(4)).isEqualTo(Montants.quantite(BigDecimal.ONE));
        assertThat(pc.totaux().get(6)).isEqualTo(Montants.quantite(new BigDecimal(8)));
        assertThat(pc.totaux().get(7)).isEqualTo(Montants.fcfa(new BigDecimal(4_800_000)));
        assertThat(vl.totaux().get(7)).isEqualTo(Montants.fcfa(new BigDecimal(30_000_000)));
        assertThat(vl.lignes()).hasSize(1);
        assertThat(pc.champs()).extracting(Champ::libelle).containsExactly("Nature de l'unité", "Compte N°", "Intitulé");
    }

    @Test
    void existantCourantReportEtSortiesProvisoiresPourMemoire() {
        Bien chaise = bien("INV-9", "Chaise visiteur", compte("2-4-1-1-02"), 12, 50_000);
        Mouvement sp = new Mouvement();
        sp.setTypeMouvement(TypeMouvement.SORTIE_PROVISOIRE);
        sp.setNumero("SP-1");
        sp.setTiers("Atelier");
        sp.setDateMouvement(JOUR.plusDays(1));
        sp.setDateRetourPrevue(JOUR.plusDays(20));
        LigneMouvement l = new LigneMouvement();
        l.setBien(chaise);
        l.setQuantite(new BigDecimal(2));
        l.setPrixUnitaire(new BigDecimal(50_000));
        sp.getLignes().add(l);

        Section s = GenerationService.grandLivreParMatiere(List.of(chaise), List.of(ecriture("INV-9", 4, 0, 50_000)), List.of(), List.of(sp), 2026, true).get(0);

        assertThat(s.lignes()).hasSize(3);
        assertThat(s.lignes().get(0).get(2)).isEqualTo("Existant au 1er janvier");
        assertThat(s.lignes().get(0).get(6)).isEqualTo(Montants.quantite(new BigDecimal(8)));
        assertThat(s.lignes().get(1).get(6)).isEqualTo(Montants.quantite(new BigDecimal(12)));
        assertThat(s.lignes().get(2)).containsSubsequence("SP-1", "Atelier");
        assertThat(s.lignes().get(2).get(8)).isEqualTo(Montants.quantite(new BigDecimal(2)));
        assertThat(s.lignes().get(2).get(9)).isEqualTo("Prévu le 30/03/2026");
        assertThat(s.lignes().get(1).get(2)).isEqualTo("Entrée (ACHAT) — Fournisseur SA");

        Mouvement retour = new Mouvement();
        retour.setTypeMouvement(TypeMouvement.RETOUR);
        retour.setMouvementOrigine(sp);
        retour.setDateMouvement(JOUR.plusDays(25));
        LigneMouvement lr = new LigneMouvement();
        lr.setBien(chaise);
        lr.setQuantite(new BigDecimal(2));
        retour.getLignes().add(lr);
        Section rendu = GenerationService.grandLivreParMatiere(List.of(chaise), List.of(ecriture("INV-9", 4, 0, 50_000)), List.of(),
                List.of(sp, retour), 2026, true).get(0);
        assertThat(rendu.lignes().get(2).get(9)).isEqualTo("04/04/2026");
        LigneMouvement doublon = new LigneMouvement();
        doublon.setBien(chaise);
        doublon.setQuantite(new BigDecimal(2));
        sp.getLignes().add(doublon);
        List<List<String>> deux = GenerationService.grandLivreParMatiere(List.of(chaise), List.of(ecriture("INV-9", 4, 0, 50_000)), List.of(),
                List.of(sp, retour), 2026, true).get(0).lignes();
        assertThat(deux.stream().map(x -> x.get(9)).filter(x -> !x.isEmpty()).toList())
                .containsExactly("04/04/2026", "Prévu le 30/03/2026");
    }

    @Test
    void exerciceClotureSansReportNeDeduitPasLOuvertureDeLExistantActuel() {
        Bien achatPosterieur = bien("INV-7", "Bureau", compte("2-4-1-1-03"), 4, 100_000);
        assertThat(GenerationService.grandLivreParMatiere(List.of(achatPosterieur), List.of(), List.of(), List.of(), 2025, false)).isEmpty();
        assertThat(GenerationService.grandLivreParMatiere(List.of(achatPosterieur), List.of(), List.of(), List.of(), 2026, true)).hasSize(1);
    }

    private static Section page(List<Section> pages, String intitule) {
        return pages.stream().filter(p -> p.champs().get(2).valeur().equals(intitule)).findFirst().orElseThrow();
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

    private static EcritureDto ecriture(String inv, int entree, int sortie, long pu) {
        return new EcritureDto(null, "STR-001", 1L, JOUR, "2-4-1-1-01", "Entrée (ACHAT) — x", "PV-1", inv,
                new BigDecimal(entree), new BigDecimal((long) entree * pu), new BigDecimal(sortie), new BigDecimal((long) sortie * pu), "Fournisseur SA");
    }
}
