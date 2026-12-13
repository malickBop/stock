package sn.masae.gcm.api.service;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import sn.masae.gcm.api.config.GcmProperties;
import sn.masae.gcm.api.dto.MouvementDtos.LigneRequest;
import sn.masae.gcm.api.dto.MouvementDtos.MouvementRequest;
import sn.masae.gcm.api.dto.RepriseDtos.*;
import sn.masae.gcm.api.reprise.RepriseLecteur;
import sn.masae.gcm.api.reprise.RepriseLecteur.*;
import sn.masae.gcm.api.security.Hashes;
import sn.masae.gcm.api.security.SecuriteService;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;
import sn.masae.gcm.common.exception.NotFoundException;
import sn.masae.gcm.common.util.Montants;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.Role;
import sn.masae.gcm.domain.enums.SousTypeMouvement;
import sn.masae.gcm.domain.enums.TypeMouvement;
import sn.masae.gcm.domain.repository.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

/**
 * Reprise des états tenus avant la plateforme : le classeur est conservé dans la GED, ses tableaux sont lus selon
 * les colonnes choisies, puis les quantités restantes (entrées − sorties) entrent dans l'existant du service
 * par une entrée « report à nouveau » validée sans circuit de signature.
 */
@Service
@Transactional
public class RepriseService {

    private static final int MAX_OBSERVATION = 255;

    private final RepriseEtatRepository reprises;
    private final RepriseCorrespondanceRepository correspondances;
    private final CompteNomenclatureRepository comptes;
    private final MouvementRepository mouvements;
    private final MouvementService mouvementService;
    private final StockService stock;
    private final ReferentielService referentiel;
    private final SecuriteService securite;
    private final AuditService audit;
    private final PieceJointeService ged;
    private final GcmProperties props;

    public RepriseService(RepriseEtatRepository reprises, RepriseCorrespondanceRepository correspondances, CompteNomenclatureRepository comptes,
                          MouvementRepository mouvements, MouvementService mouvementService, StockService stock, ReferentielService referentiel,
                          SecuriteService securite, AuditService audit, PieceJointeService ged, GcmProperties props) {
        this.reprises = reprises;
        this.correspondances = correspondances;
        this.comptes = comptes;
        this.mouvements = mouvements;
        this.mouvementService = mouvementService;
        this.stock = stock;
        this.referentiel = referentiel;
        this.securite = securite;
        this.audit = audit;
        this.ged = ged;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<RepriseDto> lister() {
        exigerComptable();
        return reprises.findByStructureIdInOrderByIdDesc(securite.perimetre()).stream().map(r -> RepriseDto.of(r, null)).toList();
    }

    public RepriseDto deposer(MultipartFile fichier, Long structureId) {
        exigerComptable();
        Structure s = referentiel.structure(structureId);
        securite.verifierPerimetre(s.getId());
        if (fichier == null || fichier.isEmpty()) throw new BusinessException(ErrorCode.PIECE_MANQUANTE, "Aucun fichier transmis");
        byte[] data;
        try {
            data = fichier.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Lecture du fichier impossible", e);
        }
        List<TableauDetecte> tableaux = analyser(data);
        RepriseEtat r = new RepriseEtat();
        r.setStructure(s);
        r.setNomFichier(nom(fichier.getOriginalFilename()));
        r.setTaille((long) data.length);
        r.setSha256(Hashes.sha256(data));
        r.setCheminStockage(ecrire(data, s.getCode()));
        reprises.save(r);
        audit.tracer("DEPOT_REPRISE", "RepriseEtat", r.getId(), s.getCode(), r.getNomFichier() + " sha256=" + r.getSha256());
        return RepriseDto.of(r, tableaux);
    }

    @Transactional(readOnly = true)
    public RepriseDto lire(Long id) {
        RepriseEtat r = reprise(id);
        return RepriseDto.of(r, analyser(contenu(r)));
    }

    @Transactional(readOnly = true)
    public ApercuDto apercu(Long id, RepriseConfig config) {
        RepriseEtat r = reprise(id);
        return apercu(lireArticles(r, config), config);
    }

    public RepriseDto integrer(Long id, RepriseConfig config) {
        RepriseEtat r = reprise(id);
        if (r.getStatut() == RepriseEtat.Statut.INTEGREE) {
            throw new BusinessException(ErrorCode.CONFLIT, "Ce fichier a déjà été intégré à l'existant");
        }
        reprises.findFirstByStructureIdAndSha256AndStatut(r.getStructure().getId(), r.getSha256(), RepriseEtat.Statut.INTEGREE).ifPresent(x -> {
            throw new BusinessException(ErrorCode.CONFLIT, "Ce classeur a déjà été intégré pour " + r.getStructure().getCode()
                    + " (reprise n°" + x.getId() + ")");
        });
        Consolidation c = lireArticles(r, config);
        ApercuDto apercu = apercu(c, config);
        List<ArticleDto> retenus = apercu.articles().stream().filter(a -> a.reste().signum() > 0).toList();
        if (retenus.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION, "Aucune quantité restante à reprendre dans l'existant");
        }
        List<String> sansCompte = retenus.stream().filter(a -> a.compteId() == null).map(ArticleDto::designation).toList();
        if (!sansCompte.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION, "Choisir un compte de la nomenclature pour : " + String.join(", ", sansCompte));
        }
        List<LigneRequest> lignes = retenus.stream().map(a -> new LigneRequest(null, a.compteId(), tronquer(a.designation(), 255), a.reste(), null,
                a.prixUnitaire(), null, null, a.identifiant(), tronquer(a.origine(), MAX_OBSERVATION))).toList();
        MouvementRequest req = new MouvementRequest(r.getStructure().getId(), config.dateReprise().getYear(), TypeMouvement.ENTREE,
                SousTypeMouvement.REPORT_A_NOUVEAU, config.dateReprise(), "Reprise n°" + r.getId(), tronquer("Reprise : " + r.getNomFichier(), 255),
                null, null, null, null, null, null, "Reprise des états antérieurs à la plateforme (fichier " + r.getNomFichier() + ")", lignes, null);
        Mouvement m = mouvementService.construire(req, true);
        mouvements.save(m);
        stock.appliquer(m);
        for (int i = 0; i < retenus.size(); i++) {
            ArticleDto a = retenus.get(i);
            Bien b = m.getLignes().get(i).getBien();
            if (a.dateAcquisition() != null) b.setDateAcquisition(a.dateAcquisition());
            if (a.identifiant() != null) b.setNumeroSerie(tronquer(a.identifiant(), 100));
            memoriser(a.designation(), a.compteId());
        }
        r.setStatut(RepriseEtat.Statut.INTEGREE);
        r.setMouvement(m);
        r.setNbArticles(retenus.size());
        r.setMontantTotal(m.getMontantTotal());
        reprises.saveAndFlush(r);
        audit.tracer("INTEGRATION_REPRISE", "RepriseEtat", r.getId(), r.getStructure().getCode(), m.getNumero() + " : " + retenus.size()
                + " article(s), " + Montants.fcfa(m.getMontantTotal()));
        return RepriseDto.of(r, null);
    }

    @Transactional(readOnly = true)
    public RepriseEtat reprise(Long id) {
        exigerComptable();
        RepriseEtat r = reprises.findById(id).orElseThrow(() -> new NotFoundException("Reprise", id));
        securite.verifierPerimetre(r.getStructure().getId());
        return r;
    }

    @Transactional(readOnly = true)
    public byte[] contenu(RepriseEtat r) {
        return ged.lire(r.getCheminStockage(), r.getSha256(), r.getNomFichier());
    }

    // ---- Lecture -----------------------------------------------------------------------------

    private void exigerComptable() {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
    }

    private static Workbook classeur(byte[] data) {
        try {
            return WorkbookFactory.create(new ByteArrayInputStream(data));
        } catch (IOException | RuntimeException e) {
            throw new BusinessException(ErrorCode.VALIDATION, "Fichier illisible : seuls les classeurs Excel (.xlsx, .xls) sont acceptés");
        }
    }

    private static List<TableauDetecte> analyser(byte[] data) {
        try (Workbook wb = classeur(data)) {
            return RepriseLecteur.analyser(wb);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private Consolidation lireArticles(RepriseEtat r, RepriseConfig config) {
        try (Workbook wb = classeur(contenu(r))) {
            List<Anomalie> anomalies = new ArrayList<>();
            List<LigneLue> lignes = new ArrayList<>();
            for (Tableau t : config.tableaux()) {
                if (t.nature() != Nature.IGNORER) lignes.addAll(RepriseLecteur.lire(wb, t, anomalies));
            }
            Consolidation c = RepriseLecteur.consolider(lignes);
            anomalies.addAll(c.anomalies());
            return new Consolidation(c.articles(), anomalies, c.lignesEntree(), c.lignesSortie());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private ApercuDto apercu(Consolidation c, RepriseConfig config) {
        List<CompteNomenclature> actifs = comptes.findAllByOrderByNumeroCompletAsc().stream().filter(CompteNomenclature::isActif).toList();
        Set<Long> idsActifs = new HashSet<>(actifs.stream().map(CompteNomenclature::getId).toList());
        List<CompteCandidat> candidats = actifs.stream().map(x -> new CompteCandidat(x.getId(), x.getLibelle())).toList();
        Map<String, Long> choisis = config.comptes() == null ? Map.of() : config.comptes();
        List<ArticleDto> articles = new ArrayList<>();
        BigDecimal entrees = BigDecimal.ZERO;
        BigDecimal sorties = BigDecimal.ZERO;
        BigDecimal restant = BigDecimal.ZERO;
        for (Article a : c.articles()) {
            Long compte = choisis.get(a.cle());
            String source = "CHOISI";
            if (compte == null || !idsActifs.contains(compte)) {
                compte = correspondances.findByDesignationNormalisee(RepriseLecteur.normaliser(a.designation()))
                        .map(x -> x.getCompte().getId()).filter(idsActifs::contains).orElse(null);
                source = "MEMORISE";
            }
            if (compte == null) {
                compte = RepriseLecteur.proposerCompte(a.designation(), candidats);
                source = compte == null ? null : "PROPOSE";
            }
            BigDecimal montantReste = Montants.montant(a.reste(), a.prixUnitaire());
            entrees = entrees.add(Montants.montant(a.quantiteEntree(), a.prixUnitaire()));
            sorties = sorties.add(Montants.montant(a.quantiteSortie(), a.prixUnitaire()));
            restant = restant.add(montantReste);
            articles.add(new ArticleDto(a.cle(), a.designation(), a.identifiant(), a.prixUnitaire(), a.quantiteEntree(), a.quantiteSortie(),
                    a.reste(), montantReste, a.origine(), a.dateAcquisition(), compte, source));
        }
        long sansCompte = articles.stream().filter(a -> a.reste().signum() > 0 && a.compteId() == null).count();
        return new ApercuDto(articles, c.anomalies(), c.lignesEntree(), c.lignesSortie(), entrees, sorties, restant, sansCompte);
    }

    private void memoriser(String designation, Long compteId) {
        String cle = tronquer(RepriseLecteur.normaliser(designation), 255);
        RepriseCorrespondance rc = correspondances.findByDesignationNormalisee(cle).orElseGet(RepriseCorrespondance::new);
        rc.setDesignationNormalisee(cle);
        rc.setCompte(referentiel.compte(compteId));
        correspondances.save(rc);
    }

    private String ecrire(byte[] data, String structure) {
        try {
            String annee = String.valueOf(LocalDate.now().getYear());
            Path dir = Path.of(props.stockageDir(), structure, annee);
            Files.createDirectories(dir);
            String nom = UUID.randomUUID() + ".xlsx";
            Files.write(dir.resolve(nom), data);
            return Path.of(structure, annee, nom).toString();
        } catch (IOException e) {
            throw new IllegalStateException("Échec d'écriture dans la GED", e);
        }
    }

    private static String nom(String original) {
        String n = original == null ? "reprise.xlsx" : Path.of(original).getFileName().toString().replaceAll("[\\r\\n\"]", "");
        return tronquer(n.isBlank() ? "reprise.xlsx" : n, 255);
    }

    private static String tronquer(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
