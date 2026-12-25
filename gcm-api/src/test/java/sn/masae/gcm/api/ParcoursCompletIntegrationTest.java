package sn.masae.gcm.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Parcours de bout en bout sur PostgreSQL réel (Liquibase + seed du classeur) : réception d'un achat soumis à commission,
 * circuit hybride complet, impact stock, livre-journal, balance, génération PDF/DOCX et préparation du compte de gestion.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ParcoursCompletIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry r) throws Exception {
        r.add("spring.datasource.url", PG::getJdbcUrl);
        r.add("spring.datasource.username", PG::getUsername);
        r.add("spring.datasource.password", PG::getPassword);
        r.add("gcm.stockage-dir", () -> tmp());
    }

    private static String ged;

    private static String tmp() {
        try {
            if (ged == null) ged = Files.createTempDirectory("gcm-ged").toString();
            return ged;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    static Long documentId;
    static Long mouvementId;

    @Test
    @Order(1)
    void seedImporteLeReferentielDuClasseur() throws Exception {
        String admin = token("admin");
        JsonNode structures = lire("/api/referentiels/structures", admin);
        assertThat(structures).hasSize(26);
        assertThat(lire("/api/referentiels/comptes", admin)).isNotEmpty();
        assertThat(lire("/api/referentiels/seuils", admin).toString()).contains("600000").contains("300000");
    }

    @Test
    @Order(2)
    void cumulOrdonnateurComptableBloque() throws Exception {
        String admin = token("admin");
        long comptableActeur = lire("/api/auth/moi", token("comptable")).path("acteurId").asLong();
        mvc.perform(post("/api/referentiels/acteurs/" + comptableActeur + "/nominations").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fonction\":\"ORDONNATEUR_PRINCIPAL\",\"structureId\":1}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @Order(3)
    void receptionCircuitHybrideEtImpactStock() throws Exception {
        String c = token("comptable");
        long compte = lire("/api/referentiels/comptes", c).get(0).path("id").asLong();
        JsonNode m = send(post("/api/mouvements"), c, """
                {"structureId":1,"typeMouvement":"ENTREE","sousType":"ACHAT","dateMouvement":"%s","referencePiece":"BL-001",
                 "tiers":"Fournisseur SA","lignes":[{"compteId":%d,"designation":"Ordinateur portable","quantite":5,
                 "natureUnite":"Unité","prixUnitaire":450000}],
                 "documentsVerification":[{"libelle":"Facture","reference":"F-12"},{"libelle":"Bon de livraison","reference":"BL-001"}]}""".formatted(LocalDate.now(), compte));
        mouvementId = m.path("id").asLong();
        documentId = m.path("documentId").asLong();
        assertThat(m.path("montantTotal").decimalValue()).isEqualByComparingTo("2250000");
        assertThat(m.path("documentsVerification").size()).isEqualTo(2);
        JsonNode dv = send(put("/api/mouvements/" + mouvementId + "/documents-verification"), c, """
                [{"libelle":"Facture","reference":"F-12"}]""");
        assertThat(dv.path("documentsVerification").size()).isEqualTo(1);

        // 2 250 000 FCFA > seuil central de 600 000 FCFA : la commission est requise, le PV ne peut être transmis sans elle.
        signer(c, "COMPTABLE", null);
        mvc.perform(post("/api/documents/" + documentId + "/transmettre").header("Authorization", c)).andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/mouvements/" + mouvementId + "/documents-verification").header("Authorization", c)
                .contentType(MediaType.APPLICATION_JSON).content("[]")).andExpect(status().is4xxClientError());
        JsonNode membres = lire("/api/referentiels/commissions", c).get(0).path("membres");
        assertThat(membres).hasSize(3);
        assertThat(membres.get(1).path("roleCommission").asText()).isEqualTo("COMPTABLE_MATIERES");
        String membre = "{\"acteurId\":%d,\"roleCommission\":\"%s\"}";
        String composition = String.join(",", membre.formatted(membres.get(0).path("acteurId").asLong(), "PRESIDENT"),
                membre.formatted(membres.get(1).path("acteurId").asLong(), "COMPTABLE_MATIERES"),
                membre.formatted(membres.get(2).path("acteurId").asLong(), "PERSONNE_RESSOURCE"));
        String commission = "{\"structureId\":1,\"referenceDecision\":\"D-3\",\"membres\":[%s]}";
        mvc.perform(post("/api/referentiels/commissions").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(commission.formatted(composition))).andExpect(status().isForbidden());
        mvc.perform(post("/api/referentiels/commissions").header("Authorization", token("admin")).contentType(MediaType.APPLICATION_JSON)
                .content(commission.formatted(composition + "," + membre.formatted(membres.get(2).path("acteurId").asLong(), "MEMBRE"))))
                .andExpect(status().isBadRequest());
        JsonNode constituee = send(post("/api/referentiels/commissions"), token("admin"), commission.formatted(composition));
        assertThat(constituee.path("membres")).hasSize(3);
        String decision = "/api/referentiels/commissions/" + constituee.path("id").asLong() + "/decision";
        mvc.perform(multipart(decision).file(pdf()).header("Authorization", c)).andExpect(status().isForbidden());
        mvc.perform(multipart(decision).file(pdf()).header("Authorization", token("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.decisionNomFichier").value("scan.pdf"));
        mvc.perform(get(decision).header("Authorization", c)).andExpect(status().isOk())
                .andExpect(content().bytes("%PDF-1.4 scan".getBytes()));
        MockMultipartFile corps = new MockMultipartFile("commission", "", "application/json",
                commission.formatted(composition).replace("D-3", "D-4").getBytes());
        mvc.perform(multipart("/api/referentiels/commissions").file(corps)
                        .file(new MockMultipartFile("fichier", "d.txt", "text/plain", "texte".getBytes()))
                        .header("Authorization", token("admin"))).andExpect(status().isBadRequest());
        assertThat(lire("/api/referentiels/commissions", c).get(0).path("referenceDecision").asText()).isEqualTo("D-3");
        mvc.perform(multipart("/api/referentiels/commissions").file(corps).file(pdf()).header("Authorization", token("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.referenceDecision").value("D-4"))
                .andExpect(jsonPath("$.decisionNomFichier").value("scan.pdf"));
        String controle = token("controle");
        JsonNode vuControle = lire("/api/documents/" + documentId, controle);
        assertThat(vuControle.path("qualitesSignables")).isEmpty();
        assertThat(vuControle.path("actionsPossibles").toString()).doesNotContain("SIGNER");
        assertThat(lire("/api/documents/" + documentId, c).path("qualitesSignables").toString()).contains("PRESIDENT_COMMISSION", "MEMBRE_COMMISSION");
        String[] roles = {"PRESIDENT_COMMISSION", "MEMBRE_COMMISSION", "MEMBRE_COMMISSION"};
        JsonNode d = null;
        String delegue = token("ordonnateur.delegue");
        assertThat(lire("/api/documents/" + documentId, delegue).path("qualitesSignables").toString()).contains("PRESIDENT_COMMISSION");
        for (int i = 0; i < 3; i++) d = signer(i == 0 ? delegue : c, roles[i], membres.get(i).path("acteurId").asLong());
        assertThat(d.path("statut").asText()).isEqualTo("SIGNE_COMMISSION");

        assertThat(send(post("/api/documents/" + documentId + "/transmettre"), c, null).path("statut").asText()).isEqualTo("EN_ATTENTE_VISA_EXTERNE");
        String o = token("ordonnateur");
        mvc.perform(post("/api/documents/" + documentId + "/valider").header("Authorization", o)).andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/documents/" + documentId + "/scan").file(pdf()).header("Authorization", c))
                .andExpect(status().isUnprocessableEntity());

        assertThat(lire("/api/documents/" + documentId, controle).path("actionsPossibles")).isEmpty();
        mvc.perform(multipart("/api/documents/" + documentId + "/visas").file(pdf()).param("typeVisa", "CBM").param("autorite", "CBM Dakar")
                .param("reference", "V-1").param("dateVisa", LocalDate.now().toString()).header("Authorization", controle)).andExpect(status().isForbidden());
        mvc.perform(post("/api/documents/" + documentId + "/rejeter").contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"x\"}")
                .header("Authorization", controle)).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/documents/" + documentId + "/visas").file(pdf()).param("typeVisa", "CBM").param("autorite", "CBM Dakar")
                .param("reference", "V-1").param("dateVisa", LocalDate.now().toString()).header("Authorization", c)).andExpect(status().isOk());
        mvc.perform(multipart("/api/documents/" + documentId + "/scan").file(pdf()).header("Authorization", c))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("SCAN_IMPORTE"));
        mvc.perform(post("/api/documents/" + documentId + "/valider").header("Authorization", c)).andExpect(status().isForbidden());
        assertThat(send(post("/api/documents/" + documentId + "/valider"), o, null).path("statut").asText()).isEqualTo("VALIDATION_FINALE");

        assertThat(lire("/api/mouvements/" + mouvementId, c).path("statut").asText()).isEqualTo("VALIDE");
        JsonNode biens = lire("/api/biens?structureId=1", c);
        assertThat(biens).hasSize(1);
        assertThat(biens.get(0).path("qteAttente").decimalValue()).isEqualByComparingTo("5");
    }

    @Test
    @Order(4)
    void livreJournalBalanceEtPerimetre() throws Exception {
        String c = token("comptable");
        JsonNode journal = lire("/api/etats/livre-journal?structureId=1", c);
        assertThat(journal).hasSize(1);
        assertThat(journal.get(0).path("montantEntree").decimalValue()).isEqualByComparingTo("2250000");
        assertThat(lire("/api/etats/balance?structureId=1", c).path("total").path("valeurFin").decimalValue()).isEqualByComparingTo("2250000");
        mvc.perform(get("/api/documents/" + documentId).header("Authorization", token("comptable.bfpa"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/documents/" + documentId)).andExpect(status().isUnauthorized());
    }

    @Test
    @Order(5)
    void generationPdfDocxEtExports() throws Exception {
        String c = token("comptable");
        byte[] p = mvc.perform(get("/api/documents/" + documentId + "/fichier?format=pdf").header("Authorization", c))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf")).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(p, 0, 5)).isEqualTo("%PDF-");
        byte[] docx = mvc.perform(get("/api/documents/" + documentId + "/fichier?format=docx").header("Authorization", c))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var w = new org.apache.poi.xwpf.extractor.XWPFWordExtractor(
                new org.apache.poi.xwpf.usermodel.XWPFDocument(new java.io.ByteArrayInputStream(docx)))) {
            assertThat(w.getText()).contains("membres de la commission").contains("Contrôleur budgétaire (CBM)").doesNotContain("Instruction Générale");
        }
        byte[] mutation = mvc.perform(get("/api/modeles/8/vierge?format=docx").header("Authorization", c))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var w = new org.apache.poi.xwpf.extractor.XWPFWordExtractor(
                new org.apache.poi.xwpf.usermodel.XWPFDocument(new java.io.ByteArrayInputStream(mutation)))) {
            assertThat(w.getText()).contains("BORDEREAU DE MUTATION").doesNotContain("Art. ").doesNotContain("Instruction Générale");
        }
        for (int n = 1; n <= 26; n++) {
            mvc.perform(get("/api/modeles/" + n + "/vierge").header("Authorization", c)).andExpect(status().isOk());
            byte[] vierge = mvc.perform(get("/api/modeles/" + n + "/vierge?format=docx").header("Authorization", c))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            try (var w = new org.apache.poi.xwpf.extractor.XWPFWordExtractor(
                    new org.apache.poi.xwpf.usermodel.XWPFDocument(new java.io.ByteArrayInputStream(vierge)))) {
                assertThat(w.getText()).contains("Modèle N° " + n).doesNotContain("Art. ");
            }
        }
        for (int n : new int[]{9, 10, 11, 12, 22}) {
            mvc.perform(get("/api/etats/modeles/" + n + "?structureId=1&format=docx").header("Authorization", c)).andExpect(status().isOk());
        }
        for (int n : new int[]{11, 12}) {
            byte[] registre = mvc.perform(get("/api/etats/modeles/" + n + "?structureId=1&format=docx").header("Authorization", c))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            try (var w = new org.apache.poi.xwpf.extractor.XWPFWordExtractor(
                    new org.apache.poi.xwpf.usermodel.XWPFDocument(new java.io.ByteArrayInputStream(registre)))) {
                assertThat(w.getText()).contains("Modèle N° " + n).doesNotContain("Date et signature").doesNotContain("Le Comptable des matières")
                        .doesNotContain("Art. ");
                if (n == 12) assertThat(w.getText()).contains("Intitulé").contains("Compte N°").contains("TOTAUX");
            }
        }
        mvc.perform(get("/api/exports/livre-journal?structureId=1&format=xlsx").header("Authorization", c)).andExpect(status().isOk());
    }

    @Test
    @Order(6)
    void sortieProvisoireRetoursPartielsEtSolde() throws Exception {
        String c = token("comptable");
        String o = token("ordonnateur");
        String delegue = token("ordonnateur.delegue");
        long bien = lire("/api/biens?structureId=1", c).get(0).path("id").asLong();
        JsonNode sp = send(post("/api/mouvements"), c, """
                {"structureId":1,"typeMouvement":"SORTIE_PROVISOIRE","sousType":"LOCATION","dateMouvement":"%s","receptionnaire":"Atelier SA",
                 "lignes":[{"bienId":%d,"quantite":3}]}""".formatted(LocalDate.now(), bien));
        assertThat(sp.hasNonNull("dateRetourPrevue")).isFalse();
        String doc = "/api/documents/" + sp.path("documentId").asLong();
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        send(post(doc + "/signatures"), o, "{\"roleSignature\":\"ORDONNATEUR\"}");
        assertThat(lire(doc, delegue).path("actionsPossibles").toString()).doesNotContain("TRANSMETTRE");
        mvc.perform(post(doc + "/transmettre").header("Authorization", delegue)).andExpect(status().isForbidden());
        send(post(doc + "/transmettre"), c, null);
        assertThat(lire(doc, delegue).path("actionsPossibles").toString()).doesNotContain("ENREGISTRER_VISA").doesNotContain("IMPORTER_SCAN");
        mvc.perform(multipart(doc + "/scan").file(pdf()).header("Authorization", delegue)).andExpect(status().isForbidden());
        mvc.perform(multipart(doc + "/visas").file(pdf()).param("typeVisa", "RECEPTIONNAIRE").param("autorite", "Atelier SA")
                .param("dateVisa", LocalDate.now().toString()).header("Authorization", c)).andExpect(status().isOk());
        mvc.perform(multipart(doc + "/scan").file(pdf()).header("Authorization", c)).andExpect(status().isOk());
        mvc.perform(post(doc + "/valider").header("Authorization", c)).andExpect(status().isForbidden());
        send(post(doc + "/valider"), delegue, null);

        JsonNode suivi = lire("/api/sorties-provisoires?structureId=1", c).get(0);
        assertThat(suivi.path("etat").asText()).isEqualTo("EN_COURS");
        assertThat(suivi.path("lignes").get(0).path("reste").decimalValue()).isEqualByComparingTo("3");
        assertThat(lire("/api/dashboard?structureId=1", c).path("sortiesProvisoiresEnCours").asLong()).isEqualTo(1);

        String retour = """
                {"structureId":1,"typeMouvement":"RETOUR","sousType":"RETOUR_PRET","dateMouvement":"%s","mouvementOrigineId":%d,
                 "lignes":[{"bienId":%d,"quantite":%d}]}""";
        long r1 = send(post("/api/mouvements"), c, retour.formatted(LocalDate.now(), sp.path("id").asLong(), bien, 1)).path("id").asLong();
        // Le retour en attente de validation est déduit du reste : 3 unités ne peuvent plus être retournées.
        mvc.perform(post("/api/mouvements").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(retour.formatted(LocalDate.now(), sp.path("id").asLong(), bien, 3))).andExpect(status().isBadRequest());
        send(post("/api/mouvements/" + r1 + "/valider"), c, null);
        suivi = lire("/api/sorties-provisoires?structureId=1", c).get(0);
        assertThat(suivi.path("etat").asText()).isEqualTo("PARTIELLEMENT_RETOURNEE");
        assertThat(suivi.path("lignes").get(0).path("reste").decimalValue()).isEqualByComparingTo("2");
        assertThat(lire("/api/dashboard?structureId=1", c).path("sortiesProvisoiresEnCours").asLong()).isEqualTo(1);

        long r2 = send(post("/api/mouvements"), c, retour.formatted(LocalDate.now(), sp.path("id").asLong(), bien, 2)).path("id").asLong();
        send(post("/api/mouvements/" + r2 + "/valider"), c, null);
        assertThat(lire("/api/sorties-provisoires?structureId=1&etat=OUVERTES", c)).isEmpty();
        assertThat(lire("/api/sorties-provisoires?structureId=1&etat=SOLDEE", c)).hasSize(1);
        assertThat(lire("/api/dashboard?structureId=1", c).path("sortiesProvisoiresEnCours").asLong()).isZero();
        JsonNode b = lire("/api/biens/" + bien, c);
        assertThat(b.path("qteSortieProvisoire").decimalValue()).isEqualByComparingTo("0");
        assertThat(b.path("existant").decimalValue()).isEqualByComparingTo("5");
    }

    @Test
    @Order(7)
    void preparationDuCompteDeGestion() throws Exception {
        String c = token("comptable");
        JsonNode r = send(post("/api/redditions?structureId=1&type=COMPTE_GESTION"), c, null);
        assertThat(r.path("id").asLong()).isPositive();
        assertThat(lire("/api/dashboard?structureId=1", c).path("valeurEntrees").decimalValue()).isEqualByComparingTo("2250000");
    }

    @Test
    @Order(8)
    void transfertEntreStructuresExigeLaConfirmationDuDestinataire() throws Exception {
        String c = token("comptable");
        String b = token("comptable.bfpa");
        long bfpa = json.readTree(mvc.perform(get("/api/auth/moi").header("Authorization", b)).andReturn().getResponse().getContentAsString())
                .path("structureId").asLong();
        long bien = lire("/api/biens?structureId=1", c).get(0).path("id").asLong();
        String transfert = """
                {"structureId":1,"typeMouvement":"SORTIE_DEFINITIVE","sousType":"TRANSFERT_EMIS","dateMouvement":"%s","structureDestinationId":%d,
                 "lignes":[{"bienId":%d,"quantite":%d}]}""";
        mvc.perform(post("/api/mouvements").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(transfert.formatted(LocalDate.now(), 1, bien, 1))).andExpect(status().isBadRequest());

        valider(send(post("/api/mouvements"), c, transfert.formatted(LocalDate.now(), bfpa, bien, 2)), c);
        assertThat(lire("/api/biens/" + bien, c).path("existant").decimalValue()).isEqualByComparingTo("3");
        JsonNode attente = lire("/api/transferts/a-receptionner", b);
        assertThat(attente).hasSize(1);
        assertThat(lire("/api/biens?structureId=" + bfpa, b)).isEmpty();
        long reception = attente.get(0).path("id").asLong();
        mvc.perform(post("/api/mouvements/" + reception + "/valider").header("Authorization", b)).andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/mouvements/" + reception + "/annuler").header("Authorization", b)).andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/mouvements/" + reception + "/confirmer-reception").header("Authorization", c)).andExpect(status().isForbidden());
        assertThat(send(post("/api/mouvements/" + reception + "/confirmer-reception"), b, null).path("statut").asText()).isEqualTo("VALIDE");
        JsonNode recus = lire("/api/biens?structureId=" + bfpa, b);
        assertThat(recus).hasSize(1);
        assertThat(recus.get(0).path("qteAttente").decimalValue()).isEqualByComparingTo("2");
        assertThat(lire("/api/transferts/a-receptionner", b)).isEmpty();
        JsonNode liees = lire("/api/mouvements/" + reception, b).path("piecesLiees");
        assertThat(liees).hasSize(1);
        assertThat(liees.get(0).path("modele").asInt()).isEqualTo(2);
        assertThat(liees.get(0).path("statut").asText()).isEqualTo("VALIDATION_FINALE");

        valider(send(post("/api/mouvements"), c, transfert.formatted(LocalDate.now(), bfpa, bien, 1)), c);
        reception = lire("/api/transferts/a-receptionner", b).get(0).path("id").asLong();
        mvc.perform(post("/api/mouvements/" + reception + "/refuser-reception").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\" \"}")).andExpect(status().isBadRequest());
        assertThat(send(post("/api/mouvements/" + reception + "/refuser-reception"), b, "{\"motif\":\"Matériel non conforme\"}")
                .path("statut").asText()).isEqualTo("ANNULE");
        assertThat(lire("/api/biens/" + bien, c).path("existant").decimalValue()).isEqualByComparingTo("3");
        assertThat(lire("/api/biens?structureId=" + bfpa, b).get(0).path("existant").decimalValue()).isEqualByComparingTo("2");
    }

    @Test
    @Order(9)
    void affectationProduitLaFicheDInventaireContradictoire() throws Exception {
        String c = token("comptable");
        JsonNode bien = null;
        for (JsonNode x : lire("/api/biens?structureId=1", c)) if (x.path("qteAttente").decimalValue().signum() > 0) { bien = x; break; }
        assertThat(bien).isNotNull();
        JsonNode acteurs = lire("/api/referentiels/acteurs?structureId=1", c);
        long detenteur = acteurs.get(acteurs.size() - 1).path("id").asLong();
        for (JsonNode a : acteurs) if (a.path("fonctions").toString().contains("DETENTEUR")) detenteur = a.path("id").asLong();
        JsonNode m = send(post("/api/mouvements"), c, """
                {"structureId":1,"typeMouvement":"AFFECTATION","sousType":"AFFECTATION_DETENTEUR","dateMouvement":"%s","detenteurDestinationId":%d,
                 "lignes":[{"bienId":%d,"quantite":1}]}""".formatted(LocalDate.now(), detenteur, bien.path("id").asLong()));
        String doc = "/api/documents/" + m.path("documentId").asLong();
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"DETENTEUR\"}");
        send(post(doc + "/transmettre"), c, null);
        mvc.perform(multipart(doc + "/scan").file(pdf()).header("Authorization", c)).andExpect(status().isOk());
        send(post(doc + "/valider"), c, null);

        bienAffecte = bien.path("id").asLong();
        JsonNode liees = lire("/api/mouvements/" + m.path("id").asLong(), c).path("piecesLiees");
        assertThat(liees).hasSize(1);
        assertThat(liees.get(0).path("modele").asInt()).isEqualTo(13);
        String fiche = "/api/documents/" + liees.get(0).path("id").asLong();
        assertThat(lire(fiche, c).path("statut").asText()).isEqualTo("BROUILLON");
        send(post(fiche + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        assertThat(send(post(fiche + "/signatures"), c, "{\"roleSignature\":\"DETENTEUR\"}").path("statut").asText()).isEqualTo("SIGNE_COMMISSION");
        send(post(fiche + "/transmettre"), c, null);
        mvc.perform(multipart(fiche + "/scan").file(pdf()).header("Authorization", c)).andExpect(status().isOk());
        assertThat(send(post(fiche + "/valider"), c, null).path("statut").asText()).isEqualTo("VALIDATION_FINALE");
        assertThat(mvc.perform(get("/api/documents/" + liees.get(0).path("id").asLong() + "/fichier").header("Authorization", c))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isNotEmpty();
    }

    private static long bienAffecte;

    @Test
    @Order(10)
    void recensementProduitUneFicheParDetenteur() throws Exception {
        String c = token("comptable");
        JsonNode r = send(post("/api/recensements"), c, "{\"structureId\":1,\"dateDebut\":\"" + LocalDate.now() + "\"}");
        StringBuilder comptages = new StringBuilder("[");
        for (JsonNode l : r.path("lignes")) {
            if (comptages.length() > 1) comptages.append(',');
            comptages.append("{\"ligneId\":").append(l.path("id").asLong()).append(",\"qtePhysique\":").append(l.path("qteTheorique").decimalValue()).append('}');
        }
        send(put("/api/recensements/" + r.path("id").asLong() + "/comptages"), c, comptages.append(']').toString());
        JsonNode clos = send(post("/api/recensements/" + r.path("id").asLong() + "/cloturer"), c, null);
        assertThat(clos.path("fiches").size()).isGreaterThanOrEqualTo(1);
        long fiche = clos.path("fiches").get(0).path("id").asLong();
        assertThat(lire("/api/documents/" + fiche, c).path("modele").asInt()).isEqualTo(13);
        send(post("/api/documents/" + fiche + "/signatures"), c, "{\"roleSignature\":\"DETENTEUR\"}");
        assertThat(mvc.perform(get("/api/documents/" + fiche + "/fichier").header("Authorization", c))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isNotEmpty();
    }

    @Test
    @Order(11)
    void repriseProduitLaFicheDInventaireContradictoire() throws Exception {
        String c = token("comptable");
        JsonNode m = send(post("/api/mouvements"), c, """
                {"structureId":1,"typeMouvement":"REPRISE","sousType":"REPRISE_DETENTEUR","dateMouvement":"%s","lignes":[{"bienId":%d,"quantite":1}]}"""
                .formatted(LocalDate.now(), bienAffecte));
        String doc = "/api/documents/" + m.path("documentId").asLong();
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"DETENTEUR\"}");
        send(post(doc + "/transmettre"), c, null);
        mvc.perform(multipart(doc + "/scan").file(pdf()).header("Authorization", c)).andExpect(status().isOk());
        send(post(doc + "/valider"), c, null);
        JsonNode liees = lire("/api/mouvements/" + m.path("id").asLong(), c).path("piecesLiees");
        assertThat(liees).hasSize(1);
        assertThat(liees.get(0).path("modele").asInt()).isEqualTo(13);
        assertThat(lire("/api/documents/" + liees.get(0).path("id").asLong(), c).path("statut").asText()).isEqualTo("BROUILLON");
    }

    @Test
    @Order(99)
    void modificationEtDesactivationUtilisateurSansMotDePasse() throws Exception {
        String admin = token("admin");
        JsonNode u = send(post("/api/admin/utilisateurs"), admin,
                "{\"login\":\"test.desactive\",\"nomComplet\":\"Test\",\"structureId\":1,\"roles\":[\"CONSULTATION\"],\"actif\":true,\"motDePasse\":\"Masae@2026\"}");
        token("test.desactive");
        send(put("/api/admin/utilisateurs/" + u.path("id").asLong()), admin,
                "{\"login\":\"test.desactive\",\"nomComplet\":\"Test\",\"structureId\":1,\"roles\":[\"CONSULTATION\"],\"actif\":false,\"motDePasse\":\"\"}");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"test.desactive\",\"motDePasse\":\"Masae@2026\"}"))
                .andExpect(status().is4xxClientError());
    }

    /**
     * Sécurité des sessions : mot de passe initial à changer avant toute action, renouvellement du jeton,
     * invalidation de toutes les connexions à la déconnexion et au changement de mot de passe.
     */
    @Test
    void motDePasseInitialRenouvellementEtInvalidationDesJetons() throws Exception {
        String admin = token("admin");
        JsonNode cree = send(post("/api/admin/utilisateurs"), admin,
                "{\"login\":\"test.session\",\"nomComplet\":\"Test session\",\"structureId\":1,\"roles\":[\"CONSULTATION\"],\"actif\":true,\"motDePasse\":\"Masae@2026\"}");
        String initial = token("test.session");
        assertThat(lire("/api/auth/moi", initial).path("motDePasseAChanger").asBoolean()).isTrue();
        mvc.perform(get("/api/referentiels/structures").header("Authorization", initial)).andExpect(status().isForbidden());

        JsonNode change = send(post("/api/auth/mot-de-passe"), initial, "{\"ancien\":\"Masae@2026\",\"nouveau\":\"Nouveau@2026!\"}");
        String courant = "Bearer " + change.path("token").asText();
        assertThat(change.path("utilisateur").path("motDePasseAChanger").asBoolean()).isFalse();
        assertThat(change.path("inactiviteMinutes").asInt()).isEqualTo(15);
        mvc.perform(get("/api/auth/moi").header("Authorization", initial)).andExpect(status().isUnauthorized());
        assertThat(lire("/api/referentiels/structures", courant)).isNotEmpty();

        String renouvele = "Bearer " + send(post("/api/auth/renouveler"), courant, null).path("token").asText();
        assertThat(lire("/api/referentiels/structures", renouvele)).isNotEmpty();

        String autrePoste = "Bearer " + json.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"test.session\",\"motDePasse\":\"Nouveau@2026!\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("token").asText();
        mvc.perform(post("/api/auth/deconnexion").header("Authorization", renouvele)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/moi").header("Authorization", renouvele)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/moi").header("Authorization", autrePoste)).andExpect(status().isUnauthorized());

        send(put("/api/admin/utilisateurs/" + cree.path("id").asLong()), admin,
                "{\"login\":\"test.session\",\"nomComplet\":\"Test session\",\"structureId\":1,\"roles\":[\"CONSULTATION\"],\"actif\":true,\"motDePasse\":\"Reinit@2026!\"}");
        boolean aChanger = json.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"test.session\",\"motDePasse\":\"Reinit@2026!\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("utilisateur").path("motDePasseAChanger").asBoolean();
        assertThat(aChanger).isTrue();
    }

    /** Réception sous le seuil : signature du comptable puis validation de l'ordonnateur délégué, sans commission ni CBM/CRF. */
    @Test
    @Order(120)
    void receptionSousLeSeuilSansCommissionNiControle() throws Exception {
        String c = token("comptable");
        long compte = lire("/api/referentiels/comptes", c).get(0).path("id").asLong();
        String reception = """
                {"structureId":1,"typeMouvement":"ENTREE","sousType":"ACHAT","dateMouvement":"%s","referencePiece":"F-SEUIL",
                 "lignes":[{"compteId":%d,"designation":"Chaise","quantite":%d,"natureUnite":"Unité","prixUnitaire":100000}]}""";
        JsonNode auSeuil = send(post("/api/mouvements"), c, reception.formatted(LocalDate.now(), compte, 6));
        assertThat(lire("/api/documents/" + auSeuil.path("documentId").asLong(), c).path("requiertCommission").asBoolean()).isTrue();

        JsonNode m = send(post("/api/mouvements"), c, reception.formatted(LocalDate.now(), compte, 5));
        String doc = "/api/documents/" + m.path("documentId").asLong();
        assertThat(lire(doc, c).path("requiertCommission").asBoolean()).isFalse();
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        assertThat(send(post(doc + "/transmettre"), c, null).path("statut").asText()).isEqualTo("EN_ATTENTE_VISA_EXTERNE");
        mvc.perform(multipart(doc + "/visas").file(pdf()).param("typeVisa", "CBM").param("autorite", "CBM")
                .param("dateVisa", LocalDate.now().toString()).header("Authorization", c)).andExpect(status().isUnprocessableEntity());
        assertThat(lire(doc, c).path("actionsPossibles").toString()).doesNotContain("ENREGISTRER_VISA").contains("IMPORTER_SCAN");
        mvc.perform(multipart(doc + "/scan").file(pdf()).file(new MockMultipartFile("fichier", "facture.pdf", "application/pdf", "%PDF-1.4 facture".getBytes()))
                .header("Authorization", c)).andExpect(status().isOk());
        assertThat(lire(doc, c).path("statut").asText()).isEqualTo("SCAN_IMPORTE");
        assertThat(lire(doc, c).path("actionsPossibles").toString()).contains("IMPORTER_SCAN");
        mvc.perform(multipart(doc + "/scan").file(new MockMultipartFile("fichier", "bl.pdf", "application/pdf", "%PDF-1.4 bl".getBytes()))
                .header("Authorization", c)).andExpect(status().isOk());
        assertThat(lire(doc, c).path("pieces").size()).isEqualTo(3);
        mvc.perform(post(doc + "/valider").header("Authorization", token("ordonnateur"))).andExpect(status().isForbidden());
        assertThat(send(post(doc + "/valider"), token("ordonnateur.delegue"), null).path("statut").asText()).isEqualTo("VALIDATION_FINALE");

        byte[] docx = mvc.perform(get(doc + "/fichier?format=docx").header("Authorization", c)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var w = new org.apache.poi.xwpf.extractor.XWPFWordExtractor(new org.apache.poi.xwpf.usermodel.XWPFDocument(new java.io.ByteArrayInputStream(docx)))) {
            assertThat(w.getText()).contains("Le Comptable des matières").contains("L'Ordonnateur délégué").contains("Validé le")
                    .doesNotContain("membres de la commission").doesNotContain("Contrôleur");
        }
    }

    /** Correction des lignes d'un brouillon non signé par le comptable ; figées dès la première signature. */
    @Test
    @Order(125)
    void modificationDesLignesDUnBrouillonNonSigne() throws Exception {
        String c = token("comptable");
        long compte = lire("/api/referentiels/comptes", c).get(0).path("id").asLong();
        String ligne = "[{\"compteId\":%d,\"designation\":\"Table\",\"quantite\":%d,\"natureUnite\":\"Unité\",\"prixUnitaire\":100000}]";
        JsonNode m = send(post("/api/mouvements"), c, """
                {"structureId":1,"typeMouvement":"ENTREE","sousType":"ACHAT","dateMouvement":"%s","referencePiece":"F-MODIF","lignes":%s}"""
                .formatted(LocalDate.now(), ligne.formatted(compte, 2)));
        String url = "/api/mouvements/" + m.path("id").asLong() + "/lignes";
        String doc = "/api/documents/" + m.path("documentId").asLong();
        assertThat(m.path("lignesModifiables").asBoolean()).isTrue();

        mvc.perform(put(url).header("Authorization", token("magasinier")).contentType(MediaType.APPLICATION_JSON)
                .content(ligne.formatted(compte, 3))).andExpect(status().isForbidden());
        mvc.perform(put(url).header("Authorization", c).contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header("Authorization", c).contentType(MediaType.APPLICATION_JSON).content(ligne.formatted(compte, 0)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0]").value(org.hamcrest.Matchers.containsString("quantite")));

        JsonNode r = send(put(url), c, ligne.formatted(compte, 7));
        assertThat(r.path("lignes")).hasSize(1);
        assertThat(r.path("montantTotal").decimalValue()).isEqualByComparingTo("700000");
        JsonNode d = lire(doc, c);
        assertThat(d.path("montantTotal").decimalValue()).isEqualByComparingTo("700000");
        assertThat(d.path("requiertCommission").asBoolean()).isTrue();

        r = send(put(url), c, ligne.formatted(compte, 3));
        assertThat(lire(doc, c).path("requiertCommission").asBoolean()).isFalse();
        send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}");
        assertThat(lire("/api/mouvements/" + m.path("id").asLong(), c).path("lignesModifiables").asBoolean()).isFalse();
        mvc.perform(put(url).header("Authorization", c).contentType(MediaType.APPLICATION_JSON).content(ligne.formatted(compte, 4)))
                .andExpect(status().isUnprocessableEntity());
    }

    /** Circuit modèle n°3 : signature du comptable, visa du réceptionnaire, scan, validation par l'ordonnateur délégué. */
    private void valider(JsonNode mouvement, String c) throws Exception {
        String doc = "/api/documents/" + mouvement.path("documentId").asLong();
        assertThat(send(post(doc + "/signatures"), c, "{\"roleSignature\":\"COMPTABLE\"}").path("statut").asText()).isEqualTo("SIGNE_COMMISSION");
        send(post(doc + "/transmettre"), c, null);
        mvc.perform(multipart(doc + "/visas").file(pdf()).param("typeVisa", "RECEPTIONNAIRE").param("autorite", "Réceptionnaire")
                .param("dateVisa", LocalDate.now().toString()).header("Authorization", c)).andExpect(status().isOk());
        mvc.perform(multipart(doc + "/scan").file(pdf()).header("Authorization", c)).andExpect(status().isOk());
        mvc.perform(post(doc + "/valider").header("Authorization", c)).andExpect(status().isForbidden());
        mvc.perform(post(doc + "/valider").header("Authorization", token("ordonnateur"))).andExpect(status().isForbidden());
        send(post(doc + "/valider"), token("ordonnateur.delegue"), null);
    }

    private JsonNode signer(String token, String role, Long acteurId) throws Exception {
        return send(post("/api/documents/" + documentId + "/signatures"), token,
                "{\"roleSignature\":\"" + role + "\",\"acteurId\":" + acteurId + "}");
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("fichier", "scan.pdf", "application/pdf", "%PDF-1.4 scan".getBytes());
    }

    private String token(String login) throws Exception {
        String r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"" + login + "\",\"motDePasse\":\"Masae@2026\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(r).path("token").asText();
    }

    private JsonNode lire(String url, String token) throws Exception {
        return json.readTree(mvc.perform(get(url).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode send(MockHttpServletRequestBuilder req, String token, String body) throws Exception {
        req.header("Authorization", token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    @Order(110)
    void gestionDesServicesDuMinistere() throws Exception {
        String admin = token("admin");
        JsonNode cree = send(post("/api/referentiels/structures"), admin,
                "{\"code\":\"STR-099\",\"libelle\":\"Service test\",\"typeService\":\"DECONCENTRE\",\"region\":\"Thiès\"}");
        long id = cree.path("id").asLong();
        assertThat(cree.path("parentCode").asText()).isNotBlank();
        JsonNode modifie = send(put("/api/referentiels/structures/" + id), admin,
                "{\"code\":\"STR-099\",\"libelle\":\"Service test modifie\",\"typeService\":\"CENTRAL\",\"active\":false}");
        assertThat(modifie.path("libelle").asText()).isEqualTo("Service test modifie");
        assertThat(modifie.path("active").asBoolean()).isFalse();
        mvc.perform(delete("/api/referentiels/structures/" + id).header("Authorization", token("comptable"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/referentiels/structures/" + id).header("Authorization", admin)).andExpect(status().isOk());
        long dage = jdbc.queryForObject("SELECT id FROM structure WHERE code = 'STR-001'", Long.class);
        mvc.perform(delete("/api/referentiels/structures/" + dage).header("Authorization", admin)).andExpect(status().isConflict());
    }

    @Test
    @Order(112)
    void miseAJourDeLaNomenclatureDesComptes() throws Exception {
        String admin = token("admin");
        String compte = "{\"groupe\":1,\"comptePrincipal\":\"24\",\"compteSecondaire\":\"249\",\"compteDivisionnaire\":\"2499\","
                + "\"sousCompte\":\"%s\",\"libelle\":\"%s\",\"natureUnite\":\"Unité\",\"actif\":%s}";
        JsonNode cree = send(post("/api/referentiels/comptes"), admin, compte.formatted("0001", "Compte test", true));
        long id = cree.path("id").asLong();
        assertThat(cree.path("numeroComplet").asText()).isEqualTo("1-24-249-2499-0001");
        mvc.perform(post("/api/referentiels/comptes").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content(compte.formatted("0001", "Doublon", true))).andExpect(status().isConflict());
        mvc.perform(put("/api/referentiels/comptes/" + id).header("Authorization", token("comptable")).contentType(MediaType.APPLICATION_JSON)
                .content(compte.formatted("0002", "Compte test", true))).andExpect(status().isForbidden());
        JsonNode modifie = send(put("/api/referentiels/comptes/" + id), admin, compte.formatted("0002", "Compte modifie", false));
        assertThat(modifie.path("numeroComplet").asText()).isEqualTo("1-24-249-2499-0002");
        assertThat(modifie.path("actif").asBoolean()).isFalse();
        assertThat(lire("/api/referentiels/comptes", admin).toString()).doesNotContain("Compte modifie");
        assertThat(lire("/api/referentiels/comptes?inactifs=true", admin).toString()).contains("Compte modifie");
        mvc.perform(delete("/api/referentiels/comptes/" + id).header("Authorization", admin)).andExpect(status().isOk());

        JsonNode utilise = lire("/api/referentiels/comptes", admin).get(0);
        mvc.perform(delete("/api/referentiels/comptes/" + utilise.path("id").asLong()).header("Authorization", admin)).andExpect(status().isConflict());
        String renumerote = "{\"groupe\":%d,\"comptePrincipal\":\"%s\",\"compteSecondaire\":\"%s\",\"compteDivisionnaire\":\"%s\",\"sousCompte\":\"9999\",\"libelle\":\"x\"}"
                .formatted(utilise.path("groupe").asInt(), utilise.path("comptePrincipal").asText(), utilise.path("compteSecondaire").asText(),
                        utilise.path("compteDivisionnaire").asText());
        mvc.perform(put("/api/referentiels/comptes/" + utilise.path("id").asLong()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content(renumerote)).andExpect(status().isConflict());
    }

    @Test
    @Order(100)
    void interoperabiliteParCleApi() throws Exception {
        String cle = "cle-test-interop-0123456789";
        jdbc.update("INSERT INTO api_client(nom, cle_hash, description) VALUES ('TEST-SIGIF', ?, 'test')", sn.masae.gcm.api.security.Hashes.sha256(cle));
        int annee = LocalDate.now().getYear();
        mvc.perform(get("/api/interop/situations").param("exercice", String.valueOf(annee))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/interop/situations").param("exercice", String.valueOf(annee)).header("X-API-Key", "mauvaise")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/interop/situations").param("exercice", String.valueOf(annee)).header("X-API-Key", cle))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].existantFin").exists());
        String json = mvc.perform(get("/api/interop/mouvements").param("exercice", String.valueOf(annee)).header("X-API-Key", cle))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode mvts = new ObjectMapper().readTree(json);
        assertThat(mvts.size()).isPositive();
        assertThat(mvts.get(0).path("dateValidation").asText()).isNotBlank();
        mvc.perform(post("/api/interop/structures").header("X-API-Key", cle)).andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/mouvements").header("X-API-Key", cle)).andExpect(status().isUnauthorized());
    }

    @Test
    @Order(125)
    void habilitationsParProfil() throws Exception {
        String admin = token("admin");
        String c = token("comptable");
        mvc.perform(get("/api/habilitations").header("Authorization", c)).andExpect(status().isForbidden());
        assertThat(lire("/api/habilitations", admin).path("fonctionnalites").toString()).contains("MODELE_26").contains("OP_SORTIE_PROVISOIRE");
        mvc.perform(put("/api/habilitations").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"role\":\"ADMIN\",\"fonctionnalite\":\"MODELE_22\"}]")).andExpect(status().isBadRequest());

        send(put("/api/habilitations"), admin, "[{\"role\":\"COMPTABLE_PRINCIPAL\",\"fonctionnalite\":\"ETAT_LIVRE_JOURNAL\"},"
                + "{\"role\":\"COMPTABLE_PRINCIPAL\",\"fonctionnalite\":\"MODELE_22\"}]");
        assertThat(lire("/api/habilitations/miennes", c).toString()).doesNotContain("ETAT_LIVRE_JOURNAL").doesNotContain("MODELE_22").contains("MODELE_10");
        mvc.perform(get("/api/etats/balance").header("Authorization", c)).andExpect(status().isForbidden());
        mvc.perform(get("/api/etats/modeles/22").param("structureId", "1").header("Authorization", c)).andExpect(status().isForbidden());
        mvc.perform(get("/api/modeles/22/vierge").header("Authorization", c)).andExpect(status().isForbidden());
        assertThat(lire("/api/modeles", c).toString()).doesNotContain("\"numero\":22,");
        lire("/api/etats/balance", admin);
        lire("/api/etats/balance", token("controle"));

        send(put("/api/habilitations"), admin, "[{\"role\":\"COMPTABLE_PRINCIPAL\",\"fonctionnalite\":\"VOIR_SORTIES\"},"
                + "{\"role\":\"COMPTABLE_PRINCIPAL\",\"fonctionnalite\":\"VOIR_REFORMES\"}]");
        JsonNode visibles = lire("/api/mouvements", c);
        assertThat(visibles.size()).isPositive();
        visibles.forEach(m -> assertThat(m.path("typeMouvement").asText()).doesNotStartWith("SORTIE").isNotEqualTo("RETOUR"));
        mvc.perform(get("/api/sorties-provisoires").header("Authorization", c)).andExpect(status().isForbidden());
        mvc.perform(get("/api/reformes").header("Authorization", c)).andExpect(status().isForbidden());
        lire("/api/recensements", c);
        assertThat(lire("/api/mouvements", admin).toString()).contains("SORTIE_");

        send(put("/api/habilitations"), admin, "[]");
        lire("/api/etats/balance", c);
        lire("/api/sorties-provisoires", c);
        assertThat(lire("/api/habilitations/miennes", c).toString()).contains("ETAT_LIVRE_JOURNAL").contains("MODELE_22");
    }

    @Test
    @Order(130)
    void repriseDesEtatsAnterieurs() throws Exception {
        String c = token("comptable");
        java.io.ByteArrayOutputStream xlsx = new java.io.ByteArrayOutputStream();
        try (org.apache.poi.ss.usermodel.Workbook wb = sn.masae.gcm.api.reprise.RepriseLecteurTest.classeur()) {
            wb.write(xlsx);
        }
        MockMultipartFile fichier = new MockMultipartFile("fichier", "fichier immo.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx.toByteArray());
        mvc.perform(multipart("/api/reprises").file(fichier).param("structureId", "1").header("Authorization", token("ordonnateur.delegue")))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/reprises").file(pdf()).param("structureId", "1").header("Authorization", c))
                .andExpect(status().isBadRequest());
        JsonNode reprise = json.readTree(mvc.perform(multipart("/api/reprises").file(fichier).param("structureId", "1").header("Authorization", c))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long id = reprise.path("id").asLong();
        assertThat(reprise.path("tableaux")).hasSize(4);

        com.fasterxml.jackson.databind.node.ObjectNode config = json.createObjectNode();
        config.put("dateReprise", LocalDate.now().toString());
        com.fasterxml.jackson.databind.node.ArrayNode tableaux = config.putArray("tableaux");
        reprise.path("tableaux").forEach(t -> tableaux.add(t.path("tableau")));
        JsonNode apercu = send(post("/api/reprises/" + id + "/apercu"), c, config.toString());
        assertThat(apercu.path("lignesEntree").asInt()).isEqualTo(6);
        assertThat(apercu.path("articlesSansCompte").asLong()).isPositive();
        assertThat(apercu.path("anomalies").toString()).contains("Scanner A3");
        mvc.perform(post("/api/reprises/" + id + "/integration").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(config.toString())).andExpect(status().isBadRequest());

        long compte = lire("/api/referentiels/comptes", c).get(0).path("id").asLong();
        com.fasterxml.jackson.databind.node.ObjectNode comptes = config.putObject("comptes");
        apercu.path("articles").forEach(a -> { if (!a.hasNonNull("compteId")) comptes.put(a.path("cle").asText(), compte); });
        JsonNode integree = send(post("/api/reprises/" + id + "/integration"), c, config.toString());
        assertThat(integree.path("statut").asText()).isEqualTo("INTEGREE");
        JsonNode mvt = lire("/api/mouvements/" + integree.path("mouvementId").asLong(), c);
        assertThat(mvt.path("statut").asText()).isEqualTo("VALIDE");
        assertThat(mvt.path("sousType").asText()).isEqualTo("REPORT_A_NOUVEAU");
        JsonNode congelateur = null;
        for (JsonNode b : lire("/api/biens?structureId=1", c)) if (b.path("designation").asText().endsWith("lateur 500L")) congelateur = b;
        assertThat(congelateur).isNotNull();
        assertThat(congelateur.path("existant").decimalValue()).isEqualByComparingTo("110");
        assertThat(congelateur.path("dateAcquisition").asText()).isEqualTo("2022-05-19");

        mvc.perform(post("/api/reprises/" + id + "/integration").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(config.toString())).andExpect(status().isConflict());
        long autre = json.readTree(mvc.perform(multipart("/api/reprises").file(fichier).param("structureId", "1").header("Authorization", c))
                .andReturn().getResponse().getContentAsString()).path("id").asLong();
        mvc.perform(post("/api/reprises/" + autre + "/integration").header("Authorization", c).contentType(MediaType.APPLICATION_JSON)
                .content(config.toString())).andExpect(status().isConflict());
        mvc.perform(get("/api/reprises/" + id + "/fichier").header("Authorization", c))
                .andExpect(status().isOk()).andExpect(header().exists("X-Content-SHA256"));
        assertThat(lire("/api/reprises", c).toString()).contains("fichier immo.xlsx");
    }
}
