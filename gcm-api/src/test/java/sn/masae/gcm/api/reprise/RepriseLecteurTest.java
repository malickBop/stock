package sn.masae.gcm.api.reprise;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import sn.masae.gcm.api.reprise.RepriseLecteur.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RepriseLecteurTest {

    /** Classeur au format des fiches tenues sous Excel (inspiré du fichier immo PCAE). */
    public static Workbook classeur() {
        Workbook wb = new XSSFWorkbook();
        Sheet e = wb.createSheet("Entree des immo");
        ligne(e, 0, "ENTREES");
        ligne(e, 1, "N°Fond de dossier", "N° Bon d'Entré (BE)", "Ref Marché/Contrat", "Fournisseur", "Libellé du marché",
                "libellé des acquisitions", "Quantité", "PU", "Valeur d'Acquisition", "Date des Acquisitions");
        ligne(e, 2, 2, "02/PCAE/22", "FD0012963", "OUMOU GROUP", "Matériel de bureau", "Photocopieur multifonction", 6, 890000, 5340000, "08/03/2022");
        ligne(e, 3, 6, "06/PCAE/22", "BL 5657", "PICOMEGA", null, "Ordinateur portable DELL VOSTRO", 35, 419000, 14665000, "13/05/2022");
        ligne(e, 4, 7, "07/PCAE/22", "AAO", "CALYPSO", null, "Réfrigérateur 300L", 170, 187000, 31790000, "19/05/2022");
        ligne(e, 5, null, null, null, null, null, "Congélateur 500L", 110, 270599, 29765890, null);
        ligne(e, 6, 8, "08/B2/PCAE", "AAO", "CFAO", null, "Moto marque suzuki", 4, 2050000, 8200000, "20/09/2022");
        ligne(e, 7, null, null, null, null, null, "Total Quartz 9000 (bidon 5 L)", 2, 15000, 30000, null);
        ligne(e, 8, "TOTAL", null, null, null, null, null, 327, null, 89790890, null);
        ligne(e, 9, null, null, null, null, null, "Total général 2022", 327, null, 89790890, null);
        ligne(e, 10, null, null, null, null, null, "Total du mois de mars", 327, 1, 89790890, null);
        Sheet s = wb.createSheet("Sorties des immo");
        ligne(s, 0, "Sorties immobilisation");
        ligne(s, 1, "N° Bon de Sortie Définitif (BSD)", "Détenteur Final", "Observation /mouvement", "libellé du matériel en mouvement",
                "Quantité", "Prix de sortie", "Valeur des sorties", "Date des sorties");
        ligne(s, 2, "12/PCAE/22", "Amadou NDIAYE", "Destockage", "Ordinateur portable", 30, 419000, 12570000, "08/07/2022");
        ligne(s, 3, null, null, null, "Réfrigérateurs (300l)", 170, 187050, 31798500, null);
        ligne(s, 4, "15/PCAE/22", "SREL KAOLACK", "Affectation", "Scanner A3", 1, 300000, 300000, "18/07/2022");
        Sheet m = wb.createSheet("Sorties mat roulant");
        ligne(m, 0, "MOTOCYCLETTES", null, null, null, null, "VEHICULES");
        ligne(m, 1, "IMMATRICULATION", "LIEUX AFFECTATION", "Quantité", "Prix de sortie", null, "MARQUE /TYPES", "IMMATRICULATION", "Quantité", "Prix de sortie");
        ligne(m, 2, "AD 2187", "SREL THIES", 1, 2050000, null, "MITSUBISHI L200", "AD 2159", 1, 19710000);
        ligne(m, 3, "AD 2188", "CPV SISSA", 1, 2050000);
        ligne(m, 4, "IMMATRICULATION", "LIEUX AFFECTATION", "Quantité", "Prix de sortie");
        ligne(m, 5, "AD 2190", "SREL FATICK", 1, 2050000);
        return wb;
    }

    private static void ligne(Sheet sh, int r, Object... valeurs) {
        Row row = sh.createRow(r);
        for (int c = 0; c < valeurs.length; c++) {
            Object v = valeurs[c];
            if (v instanceof Number n) row.createCell(c).setCellValue(n.doubleValue());
            else if (v != null) row.createCell(c).setCellValue(v.toString());
        }
    }

    @Test
    void detecteLesTableauxEtLeursColonnes() {
        List<TableauDetecte> t = RepriseLecteur.analyser(classeur());
        assertThat(t).hasSize(4);
        Tableau entrees = t.get(0).tableau();
        assertThat(entrees.nature()).isEqualTo(Nature.ENTREES);
        assertThat(entrees.ligneEntete()).isEqualTo(2);
        assertThat(entrees.colonnes()).containsEntry(Champ.NUMERO_BON, 1).containsEntry(Champ.TIERS, 3).containsEntry(Champ.DESIGNATION, 5)
                .containsEntry(Champ.QUANTITE, 6).containsEntry(Champ.PRIX_UNITAIRE, 7).containsEntry(Champ.MONTANT, 8)
                .containsEntry(Champ.DATE, 9).containsEntry(Champ.REFERENCE, 2);
        Tableau sorties = t.get(1).tableau();
        assertThat(sorties.nature()).isEqualTo(Nature.SORTIES);
        assertThat(sorties.colonnes()).containsEntry(Champ.DESIGNATION, 3).containsEntry(Champ.OBSERVATION, 2).containsEntry(Champ.TIERS, 1);
        Tableau motos = t.get(2).tableau();
        assertThat(motos.derniereColonne()).isEqualTo(3);
        assertThat(motos.colonnes()).doesNotContainKey(Champ.DESIGNATION).containsEntry(Champ.IDENTIFIANT, 0);
        assertThat(motos.designationParDefaut()).isEqualTo("MOTOCYCLETTES");
        assertThat(t.get(3).tableau().premiereColonne()).isEqualTo(5);
        assertThat(t.get(3).tableau().colonnes()).containsEntry(Champ.DESIGNATION, 5);
    }

    @Test
    void consolideLesEntreesMoinsLesSortiesRapprochees() {
        Workbook wb = classeur();
        List<Anomalie> anomalies = new ArrayList<>();
        List<LigneLue> lignes = new ArrayList<>();
        for (TableauDetecte t : RepriseLecteur.analyser(wb)) lignes.addAll(RepriseLecteur.lire(wb, t.tableau(), anomalies));
        assertThat(lignes.stream().filter(l -> l.nature() == Nature.ENTREES)).hasSize(6);
        LigneLue congelateur = lignes.stream().filter(l -> l.designation().startsWith("Congélateur")).findFirst().orElseThrow();
        assertThat(congelateur.numeroBon()).isEqualTo("07/PCAE/22");
        assertThat(congelateur.tiers()).isEqualTo("CALYPSO");

        Consolidation c = RepriseLecteur.consolider(lignes);
        assertThat(reste(c, "Ordinateur portable DELL VOSTRO")).isEqualByComparingTo("5");
        assertThat(reste(c, "Réfrigérateur 300L")).isEqualByComparingTo("0");
        assertThat(reste(c, "Moto marque suzuki")).isEqualByComparingTo("1");
        assertThat(reste(c, "Congélateur 500L")).isEqualByComparingTo("110");
        assertThat(c.articles().get(0).origine()).isEqualTo("BE 02/PCAE/22 du 08/03/2022 — OUMOU GROUP");
        anomalies.addAll(c.anomalies());
        assertThat(anomalies).extracting(Anomalie::message)
                .anyMatch(m -> m.contains("Scanner A3") && m.contains("sans entrée correspondante"))
                .anyMatch(m -> m.contains("MITSUBISHI L200") && m.contains("sans entrée correspondante"))
                .noneMatch(m -> m.contains("IMMATRICULATION"));
    }

    @Test
    void proposeLeCompteSelonLaDesignation() {
        List<CompteCandidat> comptes = List.of(new CompteCandidat(1L, "Mobilier de bureau"), new CompteCandidat(2L, "Matériel informatique"),
                new CompteCandidat(3L, "Matériel roulant"), new CompteCandidat(4L, "Consommables informatiques"));
        assertThat(RepriseLecteur.proposerCompte("Ordinateur portable HP", comptes)).isEqualTo(2L);
        assertThat(RepriseLecteur.proposerCompte("Armoires 2 battants", comptes)).isEqualTo(1L);
        assertThat(RepriseLecteur.proposerCompte("Moto marque suzuki", comptes)).isEqualTo(3L);
        assertThat(RepriseLecteur.proposerCompte("Cartouche toner", comptes)).isEqualTo(4L);
        assertThat(RepriseLecteur.proposerCompte("Réfrigérateur 300L", comptes)).isNull();
    }

    @Test
    void detecteUnTableauReduitADesignationEtQuantite() {
        Workbook wb = new XSSFWorkbook();
        Sheet s = wb.createSheet("Sorties 2024");
        ligne(s, 0, "Désignation", "Quantité");
        ligne(s, 1, "Chaise", 3);
        List<TableauDetecte> t = RepriseLecteur.analyser(wb);
        assertThat(t).hasSize(1);
        assertThat(t.get(0).tableau().nature()).isEqualTo(Nature.SORTIES);
    }

    @Test
    void preferLeTableauDetailleAuRecapitulatifPlaceAuDessus() {
        Workbook wb = new XSSFWorkbook();
        Sheet s = wb.createSheet("Entrées 2024");
        ligne(s, 0, "Désignation", "Quantité");
        ligne(s, 1, "Chaises", 3);
        ligne(s, 3, "Désignation", "Quantité", "Prix unitaire", "Date");
        ligne(s, 4, "Chaise", 3, 25000, "12/01/2024");
        List<TableauDetecte> t = RepriseLecteur.analyser(wb);
        assertThat(t).hasSize(1);
        assertThat(t.get(0).tableau().ligneEntete()).isEqualTo(4);
        assertThat(t.get(0).tableau().colonnes()).containsKey(Champ.PRIX_UNITAIRE);
    }

    @Test
    void garderUnPetitTableauVoisinDuTableauDetaille() {
        Workbook wb = new XSSFWorkbook();
        Sheet s = wb.createSheet("Mouvements");
        ligne(s, 0, "Désignation", "Quantité");
        ligne(s, 1, "Chaise", 1);
        ligne(s, 3, null, null, null, "Désignation", "Quantité", "Prix unitaire", "Date");
        ligne(s, 4, null, null, null, "Chaise", 3, 25000, "12/01/2024");
        assertThat(RepriseLecteur.analyser(wb)).extracting(d -> d.tableau().premiereColonne()).containsExactlyInAnyOrder(0, 3);
    }

    @Test
    void unCodeInventaireCommencantParTotalNEstPasUnTotal() {
        Workbook wb = new XSSFWorkbook();
        Sheet s = wb.createSheet("Entrées");
        ligne(s, 0, "Code", "Désignation", "Quantité", "Prix unitaire");
        ligne(s, 1, "TOTAL-DE-001", "Chaise", 3, 25000);
        ligne(s, 2, null, "Total pour 2024", 3, 25000);
        TableauDetecte t = RepriseLecteur.analyser(wb).get(0);
        assertThat(RepriseLecteur.lire(wb, t.tableau(), new ArrayList<>())).hasSize(1);
    }

    @Test
    void litLeResultatDesFormules() {
        Workbook wb = new XSSFWorkbook();
        Sheet s = wb.createSheet("Entrées");
        ligne(s, 0, "Désignation", "Immatriculation", "Quantité", "PU");
        ligne(s, 1, "Véhicule", null, 1, 100);
        ligne(s, 2, "Véhicule", null, 1, 100);
        s.getRow(1).createCell(1).setCellFormula("\"AD \"&\"7431\"");
        s.getRow(2).createCell(1).setCellFormula("\"AD \"&\"7432\"");
        wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
        TableauDetecte t = RepriseLecteur.analyser(wb).get(0);
        List<LigneLue> lignes = RepriseLecteur.lire(wb, t.tableau(), new ArrayList<>());
        assertThat(lignes).extracting(LigneLue::identifiant).containsExactly("AD 7431", "AD 7432");
    }

    @Test
    void imputeLaSortieSurLeBienDeMemeIdentifiant() {
        List<LigneLue> lignes = List.of(
                new LigneLue("E", 2, Nature.ENTREES, "BE1", null, "Véhicule L200", BigDecimal.ONE, BigDecimal.TEN, null, null, null, "AD 7431"),
                new LigneLue("E", 3, Nature.ENTREES, "BE1", null, "Véhicule L200", BigDecimal.ONE, BigDecimal.TEN, null, null, null, "AD 7432"),
                new LigneLue("S", 2, Nature.SORTIES, "BSD1", null, "Véhicule L200", BigDecimal.ONE, BigDecimal.TEN, null, null, null, "AD-7432"));
        Consolidation c = RepriseLecteur.consolider(lignes);
        assertThat(c.articles()).extracting(Article::identifiant, a -> a.reste().intValue())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("AD 7431", 1), org.assertj.core.groups.Tuple.tuple("AD 7432", 0));
    }

    @Test
    void unIdentifiantVideNeRapprochePasDeuxBiens() {
        List<LigneLue> lignes = List.of(
                new LigneLue("E", 2, Nature.ENTREES, "BE1", null, "Imprimante", BigDecimal.ONE, BigDecimal.TEN, null, null, null, "-"),
                new LigneLue("S", 2, Nature.SORTIES, "BSD1", null, "Moto Yamaha", BigDecimal.ONE, BigDecimal.ONE, null, null, null, "—"));
        Consolidation c = RepriseLecteur.consolider(lignes);
        assertThat(c.articles().get(0).reste().intValue()).isEqualTo(1);
    }

    private static BigDecimal reste(Consolidation c, String designation) {
        return c.articles().stream().filter(a -> a.designation().equals(designation)).findFirst().orElseThrow().reste();
    }
}
