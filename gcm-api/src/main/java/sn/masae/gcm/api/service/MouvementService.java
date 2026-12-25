package sn.masae.gcm.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.masae.gcm.api.dto.MouvementDtos.*;
import sn.masae.gcm.api.security.SecuriteService;
import sn.masae.gcm.api.workflow.ImpactHandler;
import sn.masae.gcm.api.workflow.WorkflowService;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;
import sn.masae.gcm.common.exception.NotFoundException;
import sn.masae.gcm.common.util.Montants;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;
import sn.masae.gcm.domain.repository.*;

import java.math.BigDecimal;
import java.util.*;

/**
 * Saisie des mouvements de matières et ouverture du document réglementaire associé :
 * entrée → PV de réception (M1), sortie définitive → M3, sortie provisoire → M4, affectation/reprise → M7, mutation → M8.
 * Le retour d'une sortie provisoire est validé directement par le comptable.
 */
@Service
@Transactional
public class MouvementService implements ImpactHandler {

    private static final Map<TypeMouvement, Integer> MODELE = Map.of(
            TypeMouvement.ENTREE, 1, TypeMouvement.SORTIE_DEFINITIVE, 3, TypeMouvement.SORTIE_PROVISOIRE, 4,
            TypeMouvement.AFFECTATION, 7, TypeMouvement.REPRISE, 7, TypeMouvement.MUTATION, 8);

    private final MouvementRepository mouvements;
    private final BienRepository biens;
    private final DocumentReglementaireRepository documents;
    private final ReferentielService referentiel;
    private final ActeurService acteurs;
    private final CommissionService commissions;
    private final StockService stock;
    private final WorkflowService workflow;
    private final SecuriteService securite;
    private final AuditService audit;
    private final SortieProvisoireService sortiesProvisoires;

    public MouvementService(MouvementRepository mouvements, BienRepository biens, DocumentReglementaireRepository documents,
                            ReferentielService referentiel, ActeurService acteurs, CommissionService commissions, StockService stock,
                            @org.springframework.context.annotation.Lazy WorkflowService workflow, SecuriteService securite, AuditService audit,
                            SortieProvisoireService sortiesProvisoires) {
        this.mouvements = mouvements;
        this.biens = biens;
        this.documents = documents;
        this.referentiel = referentiel;
        this.acteurs = acteurs;
        this.commissions = commissions;
        this.stock = stock;
        this.workflow = workflow;
        this.securite = securite;
        this.audit = audit;
        this.sortiesProvisoires = sortiesProvisoires;
    }

    @Transactional(readOnly = true)
    public List<MouvementDto> lister(Long structureId, Integer annee) {
        Exercice e = annee == null ? referentiel.exerciceCourant() : referentiel.exercice(annee);
        return mouvements.findByStructureIdInAndExerciceIdOrderByDateMouvementDescIdDesc(securite.perimetre(structureId), e.getId())
                .stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public MouvementDto lire(Long id) {
        return dto(mouvement(id));
    }

    public Mouvement mouvement(Long id) {
        Mouvement m = mouvements.findById(id).orElseThrow(() -> new NotFoundException("Mouvement", id));
        securite.verifierPerimetre(m.getStructure().getId());
        return m;
    }

    public MouvementDto dto(Mouvement m) {
        Integer modele = MODELE.get(m.getTypeMouvement());
        DocumentReglementaire d = modele == null ? null : documents.findFirstByMouvementIdAndModele(m.getId(), modele).orElse(null);
        List<PieceLieeDto> liees = documents.findByMouvementId(m.getId()).stream()
                .filter(x -> d == null || !x.getId().equals(d.getId()))
                .sorted(java.util.Comparator.comparing(DocumentReglementaire::getId))
                .map(PieceLieeDto::of).toList();
        return MouvementDto.of(m, d, lignesModifiables(m, d), liees);
    }

    /** Création d'un mouvement par le comptable des matières (ou le magasinier pour préparation). */
    public MouvementDto creer(MouvementRequest r) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE, Role.MAGASINIER);
        Mouvement m = construire(r, true);
        mouvements.save(m);
        Integer modele = MODELE.get(m.getTypeMouvement());
        if (modele != null) {
            BigDecimal montant = m.getMontantTotal();
            boolean commission = false;
            if (modele == 1) {
                BigDecimal seuil = referentiel.seuilReception(m.getStructure());
                commission = montant.compareTo(seuil) >= 0;
                if (commission) {
                    // Art. 44-45 : réception par commission obligatoire au-delà du seuil.
                    commissions.commissionComplete(m.getStructure(), m.getExercice());
                }
            }
            DocumentReglementaire d = workflow.creer(modele, m.getStructure(), m.getExercice(), montant, commission);
            d.setMouvement(m);
            m.setStatut(StatutMouvement.EN_COURS);
        }
        audit.tracer("CREATION", "Mouvement", m.getId(), m.getStructure().getCode(), m.getTypeMouvement() + " " + m.getNumero()
                + " montant=" + Montants.fcfa(m.getMontantTotal()));
        return dto(m);
    }

    /**
     * Correction des lignes par le comptable des matières tant que la pièce est en brouillon et non signée :
     * les lignes sont remplacées avec les mêmes contrôles qu'à la saisie, le montant de la pièce et le besoin de commission recalculés.
     */
    public MouvementDto modifierLignes(Long id, List<LigneRequest> lignes) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
        Mouvement m = mouvement(id);
        securite.verifierPerimetre(m.getStructure().getId());
        Integer modele = MODELE.get(m.getTypeMouvement());
        DocumentReglementaire d = modele == null ? null : documents.findFirstByMouvementIdAndModele(m.getId(), modele).orElse(null);
        if (!lignesModifiables(m, d)) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE,
                    "Les lignes ne sont modifiables que sur une opération en brouillon dont la pièce n'est pas encore signée");
        }
        if (m.getExercice().isCloture()) {
            throw new BusinessException(ErrorCode.EXERCICE_CLOTURE, "Exercice " + m.getExercice().getAnnee() + " clôturé");
        }
        if (lignes == null || lignes.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION, "L'opération doit comporter au moins une ligne");
        }
        String avant = m.getLignes().size() + " ligne(s), " + Montants.fcfa(m.getMontantTotal());
        m.getLignes().clear();
        for (LigneRequest lr : lignes) {
            m.addLigne(ligne(m, lr));
        }
        if (m.getMouvementOrigine() != null) verifierRetour(m);
        if (d != null) {
            BigDecimal montant = m.getMontantTotal();
            d.setMontantTotal(montant);
            if (modele == 1) {
                boolean commission = montant.compareTo(referentiel.seuilReception(m.getStructure())) >= 0;
                if (commission) commissions.commissionComplete(m.getStructure(), m.getExercice());
                d.setRequiertCommission(commission);
            }
        }
        audit.tracer("MODIFICATION", "Mouvement", m.getId(), m.getStructure().getCode(),
                "Lignes " + m.getNumero() + " : " + avant + " → " + m.getLignes().size() + " ligne(s), " + Montants.fcfa(m.getMontantTotal()));
        return dto(m);
    }

    private static boolean lignesModifiables(Mouvement m, DocumentReglementaire d) {
        if (m.getStatut() == StatutMouvement.VALIDE || m.getStatut() == StatutMouvement.ANNULE || estReceptionTransfert(m)) return false;
        return d == null ? m.getTypeMouvement() == TypeMouvement.RETOUR
                : d.getStatut() == StatutWorkflow.BROUILLON && d.getSignatures().isEmpty();
    }

    /** Ajout ou retrait des documents de vérification du PV de réception tant qu'il n'est pas signé. */
    public MouvementDto modifierDocumentsVerification(Long id, List<DocumentVerificationDto> docs) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE, Role.MAGASINIER);
        Mouvement m = mouvement(id);
        securite.verifierPerimetre(m.getStructure().getId());
        DocumentReglementaire d = m.getTypeMouvement() == TypeMouvement.ENTREE
                ? documents.findFirstByMouvementIdAndModele(m.getId(), 1).orElse(null) : null;
        if (d == null || d.getStatut() != StatutWorkflow.BROUILLON || !d.getSignatures().isEmpty()) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE,
                    "Les documents de vérification ne sont modifiables que sur un PV de réception en brouillon, avant toute signature");
        }
        appliquerDocumentsVerification(m, docs);
        audit.tracer("MODIFICATION", "Mouvement", m.getId(), m.getStructure().getCode(),
                "Documents de vérification : " + m.getDocumentsVerification().size());
        return dto(m);
    }

    private static void appliquerDocumentsVerification(Mouvement m, List<DocumentVerificationDto> docs) {
        m.getDocumentsVerification().clear();
        if (docs == null) return;
        docs.stream().filter(x -> x.libelle() != null && !x.libelle().isBlank())
                .forEach(x -> m.getDocumentsVerification().add(new sn.masae.gcm.domain.entity.DocumentVerification(x.libelle().trim(),
                        x.reference() == null || x.reference().isBlank() ? null : x.reference().trim())));
    }

    /** Validation directe (retours de sortie provisoire). */
    public MouvementDto validerDirect(Long id) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
        Mouvement m = mouvement(id);
        if (MODELE.containsKey(m.getTypeMouvement())) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE, "Ce mouvement doit être validé via le circuit de son document réglementaire");
        }
        if (estReceptionTransfert(m)) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE, "Un transfert reçu se confirme ou se refuse par la structure destinataire");
        }
        stock.appliquer(m);
        audit.tracer("VALIDATION", "Mouvement", m.getId(), m.getStructure().getCode(), m.getNumero());
        return dto(m);
    }

    // ---- Transferts entre structures ------------------------------------------------------

    /** Transferts émis vers les structures du périmètre, en attente de confirmation de réception. */
    @Transactional(readOnly = true)
    public List<MouvementDto> transfertsAReceptionner(Long structureId) {
        return receptionsEnAttente(securite.perimetre(structureId)).stream().map(this::dto).toList();
    }

    public List<Mouvement> receptionsEnAttente(Collection<Long> structureIds) {
        return structureIds.isEmpty() ? List.of()
                : mouvements.findByStructureIdInAndTypeMouvementAndSousTypeAndStatutAndMouvementOrigineIsNotNullOrderByDateMouvementAscIdAsc(
                structureIds, TypeMouvement.ENTREE, SousTypeMouvement.TRANSFERT_RECU, StatutMouvement.BROUILLON);
    }

    /** La structure destinataire confirme la réception : l'entrée est alors passée dans son existant et son livre-journal. */
    public MouvementDto confirmerReception(Long id) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
        Mouvement m = receptionEnAttente(id);
        reporterSiCloture(m);
        java.time.LocalDate today = ReferentielService.aujourdHui();
        if (today.getYear() == m.getExercice().getAnnee() && today.isAfter(m.getDateMouvement())) m.setDateMouvement(today);
        m.setObservations("Transfert émis par " + m.getMouvementOrigine().getStructure().getCode() + " — réception confirmée");
        stock.appliquer(m);
        bonEntree(m, null);
        audit.tracer("CONFIRMATION_RECEPTION", "Mouvement", m.getId(), m.getStructure().getCode(),
                m.getNumero() + " (transfert " + m.getMouvementOrigine().getNumero() + ")");
        return dto(m);
    }

    /** La structure destinataire refuse la réception : les biens sont réintégrés dans l'existant de la structure émettrice. */
    public MouvementDto refuserReception(Long id, String motif) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
        if (motif == null || motif.isBlank()) throw new BusinessException(ErrorCode.VALIDATION, "Le motif du refus est obligatoire");
        Mouvement m = receptionEnAttente(id);
        reporterSiCloture(m);
        Mouvement emis = m.getMouvementOrigine();
        m.setStatut(StatutMouvement.ANNULE);
        m.setObservations("Réception refusée : " + motif.trim());
        Mouvement r = new Mouvement();
        r.setStructure(emis.getStructure());
        r.setExercice(m.getExercice());
        r.setTypeMouvement(TypeMouvement.ENTREE);
        r.setSousType(SousTypeMouvement.TRANSFERT_RECU);
        r.setDateMouvement(m.getDateMouvement());
        r.setReferencePiece(emis.getNumero());
        r.setTiers(m.getStructure().getCode());
        r.setMouvementOrigine(emis);
        r.setObservations("Réintégration après refus de " + m.getStructure().getCode() + " : " + motif.trim());
        // Réintégration au prix auquel la sortie a été passée (repris sur l'entrée en attente).
        for (int i = 0; i < emis.getLignes().size(); i++) {
            r.addLigne(copie(emis.getLignes().get(i), emis.getLignes().get(i).getBien(), m.getLignes().get(i).getPrixUnitaire()));
        }
        r.setNumero(numero(r));
        mouvements.save(r);
        stock.appliquer(r);
        bonEntree(r, null);
        if (emis.getTypeMouvement() == TypeMouvement.MUTATION) stock.remettreEnService(r, emis.getDetenteurSource());
        audit.tracer("REFUS_RECEPTION", "Mouvement", m.getId(), m.getStructure().getCode(), m.getNumero() + " : " + motif.trim());
        return dto(m);
    }

    /** Seul un comptable de la structure destinataire elle-même confirme ou refuse (pas une structure de rattachement). */
    private Mouvement receptionEnAttente(Long id) {
        Mouvement m = mouvement(id);
        if (!m.getStructure().getId().equals(securite.courant().structureId())) {
            throw new BusinessException(ErrorCode.ACCES_REFUSE, "Seul le comptable de " + m.getStructure().getCode() + " peut confirmer ou refuser cette réception");
        }
        if (!estReceptionTransfert(m) || m.getStatut() != StatutMouvement.BROUILLON) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE, m.getNumero() + " n'est pas un transfert reçu en attente de confirmation");
        }
        return m;
    }

    /** Un transfert encore en transit à la clôture de son exercice est reporté sur l'exercice ouvert. */
    private void reporterSiCloture(Mouvement m) {
        if (!m.getExercice().isCloture()) return;
        Exercice e = referentiel.exerciceCourant();
        java.time.LocalDate today = ReferentielService.aujourdHui();
        String numero = numero(m, e);
        m.setExercice(e);
        m.setDateMouvement(today.getYear() == e.getAnnee() ? today : java.time.LocalDate.of(e.getAnnee(), 1, 1));
        m.setNumero(numero);
    }

    private static boolean estReceptionTransfert(Mouvement m) {
        return m.getTypeMouvement() == TypeMouvement.ENTREE && m.getSousType() == SousTypeMouvement.TRANSFERT_RECU && m.getMouvementOrigine() != null;
    }

    private static boolean estTransfertInterStructures(Mouvement m) {
        boolean type = m.getTypeMouvement() == TypeMouvement.MUTATION
                || (m.getTypeMouvement() == TypeMouvement.SORTIE_DEFINITIVE && m.getSousType() == SousTypeMouvement.TRANSFERT_EMIS);
        return type && m.getStructureDestination() != null && !m.getStructureDestination().getId().equals(m.getStructure().getId());
    }

    /** Après validation d'un transfert émis : entrée en attente de confirmation chez la structure destinataire. */
    private void ouvrirReceptionTransfert(Mouvement emis) {
        Mouvement r = new Mouvement();
        r.setStructure(emis.getStructureDestination());
        r.setExercice(emis.getExercice());
        r.setTypeMouvement(TypeMouvement.ENTREE);
        r.setSousType(SousTypeMouvement.TRANSFERT_RECU);
        r.setDateMouvement(emis.getDateMouvement());
        r.setReferencePiece(emis.getNumero());
        r.setTiers(emis.getStructure().getCode());
        r.setMouvementOrigine(emis);
        r.setObservations("Transfert émis par " + emis.getStructure().getCode() + " — réception à confirmer");
        // Prix courant du bien : celui de l'écriture de sortie passée chez l'émetteur.
        for (LigneMouvement le : emis.getLignes()) r.addLigne(copie(le, null, le.getBien().getPrixUnitaire()));
        r.setNumero(numero(r));
        mouvements.save(r);
        audit.tracer("TRANSFERT_EMIS", "Mouvement", r.getId(), r.getStructure().getCode(), emis.getNumero() + " → " + r.getNumero());
    }

    private static LigneMouvement copie(LigneMouvement le, Bien bien, BigDecimal prix) {
        LigneMouvement l = new LigneMouvement();
        l.setBien(bien);
        l.setCompte(le.getCompte());
        l.setDesignation(le.getDesignation());
        l.setNatureUnite(le.getNatureUnite());
        l.setPrixUnitaire(prix);
        l.setQuantite(le.getQuantite());
        l.setMontant(Montants.montant(le.getQuantite(), prix));
        l.setEtat(le.getBien() == null ? le.getEtat() : le.getBien().getEtat());
        return l;
    }

    public void annuler(Long id) {
        securite.exiger(Role.COMPTABLE_PRINCIPAL, Role.COMPTABLE_SECONDAIRE);
        Mouvement m = mouvement(id);
        if (estReceptionTransfert(m)) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE, "Un transfert reçu ne s'annule pas : le refuser pour réintégrer les biens chez l'émetteur");
        }
        if (m.getStatut() == StatutMouvement.VALIDE) {
            throw new BusinessException(ErrorCode.WORKFLOW_TRANSITION_INVALIDE, "Un mouvement validé ne peut être annulé : passer une écriture inverse");
        }
        m.setStatut(StatutMouvement.ANNULE);
        audit.tracer("ANNULATION", "Mouvement", m.getId(), m.getStructure().getCode(), m.getNumero());
    }

    /**
     * Chaque ligne d'un retour doit porter sur un bien de la sortie provisoire d'origine, sans excéder le reste à retourner
     * (quantité sortie moins les retours déjà saisis et non annulés).
     */
    private void verifierRetour(Mouvement m) {
        Mouvement o = m.getMouvementOrigine();
        Map<Long, BigDecimal> reste = sortiesProvisoires.reste(o, false);
        if (m.getId() != null) {
            // Correction d'un retour déjà enregistré : ses propres lignes ne s'imputent pas sur le reste à retourner.
            m.getLignes().stream().filter(l -> l.getBien() != null)
                    .forEach(l -> reste.computeIfPresent(l.getBien().getId(), (k, v) -> v.add(l.getQuantite())));
        }
        Map<Long, BigDecimal> demande = new HashMap<>();
        for (LigneMouvement l : m.getLignes()) {
            if (l.getBien() == null || !reste.containsKey(l.getBien().getId())) {
                throw new BusinessException(ErrorCode.VALIDATION, "Le retour ne peut porter que sur les biens de la sortie provisoire " + o.getNumero());
            }
            Long id = l.getBien().getId();
            BigDecimal total = demande.merge(id, l.getQuantite(), BigDecimal::add);
            if (total.compareTo(reste.get(id)) > 0) {
                throw new BusinessException(ErrorCode.VALIDATION, "Le retour de " + l.getBien().getNumeroInventaire() + " excède le reste à retourner sur "
                        + o.getNumero() + " (" + Montants.quantite(reste.get(id)) + ")");
            }
        }
    }

    /**
     * Construit un mouvement à partir de la requête, avec tous les contrôles de cohérence.
     *
     * @param controleSaisie vrai pour une saisie utilisateur (périmètre, exercice ouvert)
     */
    public Mouvement construire(MouvementRequest r, boolean controleSaisie) {
        Structure s = referentiel.structure(r.structureId());
        if (controleSaisie) securite.verifierPerimetre(s.getId());
        if (controleSaisie && !s.isActive()) {
            throw new BusinessException(ErrorCode.VALIDATION, "Le service " + s.getCode() + " est désactivé : aucun nouveau mouvement n'est possible");
        }
        Exercice e = referentiel.exerciceOuvert(r.exercice());
        if (r.dateMouvement().getYear() != e.getAnnee()) {
            throw new BusinessException(ErrorCode.VALIDATION, "La date du mouvement doit appartenir à l'exercice " + e.getAnnee());
        }
        verifierSousType(r.typeMouvement(), r.sousType());
        Mouvement m = new Mouvement();
        m.setStructure(s);
        m.setExercice(e);
        m.setTypeMouvement(r.typeMouvement());
        m.setSousType(r.sousType());
        m.setDateMouvement(r.dateMouvement());
        m.setReferencePiece(r.referencePiece());
        m.setTiers(r.tiers());
        m.setReceptionnaire(r.receptionnaire());
        m.setDateRetourPrevue(r.dateRetourPrevue());
        m.setObservations(r.observations());
        appliquerDocumentsVerification(m, r.documentsVerification());
        if (r.structureDestinationId() != null) m.setStructureDestination(referentiel.structure(r.structureDestinationId()));
        if (r.detenteurSourceId() != null) m.setDetenteurSource(acteurs.acteur(r.detenteurSourceId()));
        if (r.detenteurDestinationId() != null) m.setDetenteurDestination(acteurs.acteur(r.detenteurDestinationId()));
        switch (r.typeMouvement()) {
            case SORTIE_PROVISOIRE -> {
                if (r.dateRetourPrevue() != null && !r.dateRetourPrevue().isAfter(r.dateMouvement())) {
                    throw new BusinessException(ErrorCode.VALIDATION, "La date de retour prévue doit être postérieure à la sortie");
                }
                if (r.receptionnaire() == null || r.receptionnaire().isBlank()) {
                    throw new BusinessException(ErrorCode.VALIDATION, "Le réceptionnaire de la sortie provisoire est obligatoire");
                }
            }
            case SORTIE_DEFINITIVE -> {
                if (r.receptionnaire() == null && r.tiers() == null && m.getStructureDestination() == null) {
                    throw new BusinessException(ErrorCode.VALIDATION, "Le bénéficiaire / réceptionnaire de la sortie est obligatoire");
                }
                if (r.sousType() == SousTypeMouvement.TRANSFERT_EMIS
                        && (m.getStructureDestination() == null || m.getStructureDestination().getId().equals(s.getId()))) {
                    throw new BusinessException(ErrorCode.VALIDATION, "Un transfert émis exige une structure destinataire différente de l'émettrice");
                }
            }
            case AFFECTATION -> {
                if (m.getDetenteurDestination() == null) throw new BusinessException(ErrorCode.VALIDATION, "Le détenteur bénéficiaire est obligatoire");
            }
            case MUTATION -> {
                if (m.getStructureDestination() == null && m.getDetenteurDestination() == null) {
                    throw new BusinessException(ErrorCode.VALIDATION, "La mutation exige une structure ou un détenteur de destination");
                }
            }
            case RETOUR -> {
                if (r.mouvementOrigineId() == null) throw new BusinessException(ErrorCode.VALIDATION, "Le retour doit référencer la sortie provisoire d'origine");
                Mouvement o = mouvement(r.mouvementOrigineId());
                if (o.getTypeMouvement() != TypeMouvement.SORTIE_PROVISOIRE || o.getStatut() != StatutMouvement.VALIDE) {
                    throw new BusinessException("Le mouvement d'origine doit être une sortie provisoire validée");
                }
                m.setMouvementOrigine(o);
            }
            default -> { }
        }
        for (LigneRequest lr : r.lignes()) {
            m.addLigne(ligne(m, lr));
        }
        if (m.getTypeMouvement() == TypeMouvement.REPRISE) detenteurReprise(m);
        if (m.getMouvementOrigine() != null) verifierRetour(m);
        m.setNumero(numero(m));
        return m;
    }

    private LigneMouvement ligne(Mouvement m, LigneRequest lr) {
        LigneMouvement l = new LigneMouvement();
        if (lr.bienId() != null) {
            Bien b = biens.findById(lr.bienId()).orElseThrow(() -> new NotFoundException("Bien", lr.bienId()));
            if (!b.getStructure().getId().equals(m.getStructure().getId())) {
                throw new BusinessException(ErrorCode.VALIDATION, "Le bien " + b.getNumeroInventaire() + " n'appartient pas à la structure " + m.getStructure().getCode());
            }
            controlerDisponibilite(m, b, lr.quantite());
            l.setBien(b);
            l.setCompte(b.getCompte());
            l.setDesignation(b.getDesignation());
            l.setNatureUnite(b.getNatureUnite());
            l.setPrixUnitaire(m.getTypeMouvement() == TypeMouvement.ENTREE && lr.prixUnitaire() != null ? lr.prixUnitaire() : b.getPrixUnitaire());
        } else {
            if (m.getTypeMouvement() != TypeMouvement.ENTREE) {
                throw new BusinessException(ErrorCode.VALIDATION, "Seule une entrée peut créer un nouveau bien : sélectionner un bien de l'existant");
            }
            if (lr.compteId() == null || lr.designation() == null || lr.designation().isBlank() || lr.prixUnitaire() == null) {
                throw new BusinessException(ErrorCode.VALIDATION, "Compte, désignation et prix unitaire sont obligatoires pour un nouveau bien");
            }
            CompteNomenclature c = referentiel.compte(lr.compteId());
            l.setCompte(c);
            l.setDesignation(lr.designation().trim());
            l.setNatureUnite(lr.natureUnite() == null || lr.natureUnite().isBlank() ? (c.getNatureUnite() == null ? "Unité" : c.getNatureUnite()) : lr.natureUnite());
            l.setPrixUnitaire(lr.prixUnitaire());
        }
        l.setQuantite(lr.quantite());
        l.setMontant(Montants.montant(lr.quantite(), l.getPrixUnitaire()));
        l.setEtat(lr.etat());
        l.setObservation(lr.observation());
        return l;
    }

    /** Contrôle anticipé (à la saisie) ; le contrôle définitif a lieu à la validation. */
    private void controlerDisponibilite(Mouvement m, Bien b, BigDecimal q) {
        BigDecimal dispo = switch (m.getTypeMouvement()) {
            case SORTIE_DEFINITIVE -> EnumSet.of(SousTypeMouvement.VENTE, SousTypeMouvement.DESTRUCTION, SousTypeMouvement.CESSION)
                    .contains(m.getSousType()) ? b.getQteReforme() : b.getQteAttente().add(b.getQteService());
            case SORTIE_PROVISOIRE -> b.getQteAttente().add(b.getQteService());
            case AFFECTATION -> b.getQteAttente();
            case REPRISE, MUTATION -> b.getQteService();
            case RETOUR -> b.getQteSortieProvisoire();
            default -> null;
        };
        if (dispo != null && dispo.compareTo(q) < 0) {
            String msg = switch (m.getTypeMouvement()) {
                case AFFECTATION -> "Affectation impossible : le bien doit avoir été préalablement entré et être en attente d'affectation";
                case MUTATION -> "Mutation impossible : seuls les biens en service peuvent être mutés";
                default -> "Quantité disponible insuffisante";
            };
            throw new BusinessException(ErrorCode.STOCK_INSUFFISANT, msg + " (" + b.getNumeroInventaire() + " : disponible "
                    + Montants.quantite(dispo) + ", demandé " + Montants.quantite(q) + ")");
        }
    }

    private static void verifierSousType(TypeMouvement t, SousTypeMouvement s) {
        Set<SousTypeMouvement> ok = switch (t) {
            case ENTREE -> EnumSet.of(SousTypeMouvement.ACHAT, SousTypeMouvement.DON, SousTypeMouvement.LEGS, SousTypeMouvement.PRODUCTION,
                    SousTypeMouvement.TRANSFERT_RECU, SousTypeMouvement.EXCEDENT_INVENTAIRE, SousTypeMouvement.REPORT_A_NOUVEAU);
            case SORTIE_DEFINITIVE -> EnumSet.of(SousTypeMouvement.CONSOMMATION, SousTypeMouvement.VENTE, SousTypeMouvement.DESTRUCTION,
                    SousTypeMouvement.CESSION, SousTypeMouvement.PERTE, SousTypeMouvement.VOL, SousTypeMouvement.TRANSFERT_EMIS,
                    SousTypeMouvement.MANQUANT_INVENTAIRE);
            case SORTIE_PROVISOIRE -> EnumSet.of(SousTypeMouvement.PRET, SousTypeMouvement.REPARATION, SousTypeMouvement.EXPOSITION,
                    SousTypeMouvement.LOCATION);
            case RETOUR -> EnumSet.of(SousTypeMouvement.RETOUR_PRET);
            case AFFECTATION -> EnumSet.of(SousTypeMouvement.AFFECTATION_DETENTEUR);
            case REPRISE -> EnumSet.of(SousTypeMouvement.REPRISE_DETENTEUR);
            case MUTATION -> EnumSet.of(SousTypeMouvement.MUTATION_INTERNE, SousTypeMouvement.TRANSFERT_EMIS);
        };
        if (!ok.contains(s)) {
            throw new BusinessException(ErrorCode.VALIDATION, "Sous-type " + s + " incompatible avec le type " + t);
        }
    }

    private String numero(Mouvement m) {
        return numero(m, m.getExercice());
    }

    /** Numéro dans l'exercice donné, calculé avant que le mouvement y soit rattaché (sinon il se compterait lui-même). */
    private String numero(Mouvement m, Exercice exercice) {
        String prefixe = switch (m.getTypeMouvement()) {
            case ENTREE -> "E";
            case SORTIE_DEFINITIVE -> "SD";
            case SORTIE_PROVISOIRE -> "SP";
            case RETOUR -> "R";
            case AFFECTATION -> "AF";
            case REPRISE -> "RP";
            case MUTATION -> "MU";
        };
        long n = mouvements.countByStructureIdAndExerciceId(m.getStructure().getId(), exercice.getId()) + 1;
        return prefixe + "-" + exercice.getAnnee() + "-" + String.format("%05d", n);
    }

    // ---- Impact à la validation finale -----------------------------------------------------

    @Override
    public boolean supporte(DocumentReglementaire d) {
        return d.getMouvement() != null && MODELE.containsValue(d.getModele());
    }

    @Override
    public void appliquer(DocumentReglementaire d) {
        Mouvement m = d.getMouvement();
        // Lu avant l'impact : une reprise retire le détenteur du bien.
        Acteur detenteurFiche = detenteurFicheInventaire(d, m);
        stock.appliquer(m);
        if (estTransfertInterStructures(m)) ouvrirReceptionTransfert(m);
        if (d.getModele() == 1) {
            // Le bon d'entrée (M2) est généré après clôture du PV de réception.
            bonEntree(m, d);
        }
        if (detenteurFiche != null) {
            // Fiche d'inventaire individuel contradictoire (M13, matières du 1er groupe) : le détenteur et le comptable
            // constatent ensemble les biens remis (affectation, mutation) ou rendus (reprise).
            BigDecimal premierGroupe = m.getLignes().stream().filter(MouvementService::premierGroupe)
                    .map(l -> Montants.nz(l.getMontant())).reduce(BigDecimal.ZERO, BigDecimal::add);
            DocumentReglementaire fiche = workflow.creer(13, m.getStructure(), m.getExercice(), premierGroupe, false);
            fiche.setMouvement(m);
            fiche.setDocumentParent(d);
            fiche.setDetenteur(detenteurFiche);
        }
    }

    /** Détenteur de la fiche M13 à produire après un bordereau n°7 ou n°8 interne portant sur le 1er groupe, sinon {@code null}. */
    private static Acteur detenteurFicheInventaire(DocumentReglementaire d, Mouvement m) {
        if ((d.getModele() != 7 && d.getModele() != 8) || estTransfertInterStructures(m)
                || m.getLignes().stream().noneMatch(MouvementService::premierGroupe)) return null;
        return m.getTypeMouvement() == TypeMouvement.REPRISE ? m.getDetenteurSource() : m.getDetenteurDestination();
    }

    /** Une reprise (bordereau n°7) porte sur les biens d'un seul détenteur, déduit des biens repris s'il n'est pas indiqué. */
    private static void detenteurReprise(Mouvement m) {
        Set<Acteur> detenteurs = new LinkedHashSet<>();
        if (m.getDetenteurSource() != null) detenteurs.add(m.getDetenteurSource());
        m.getLignes().stream().map(LigneMouvement::getBien).filter(Objects::nonNull).map(Bien::getDetenteur).filter(Objects::nonNull)
                .forEach(detenteurs::add);
        if (detenteurs.stream().map(Acteur::getId).distinct().count() > 1) {
            throw new BusinessException(ErrorCode.VALIDATION, "Une reprise ne concerne qu'un détenteur : saisir un bordereau par détenteur");
        }
        if (m.getDetenteurSource() == null && !detenteurs.isEmpty()) m.setDetenteurSource(detenteurs.iterator().next());
    }

    private static boolean premierGroupe(LigneMouvement l) {
        return Integer.valueOf(1).equals(l.getCompte().getGroupe());
    }

    /** Bon d'entrée dans l'existant (M2) d'une entrée passée dans l'existant ; pièce sans circuit, validée dès sa création. */
    private void bonEntree(Mouvement m, DocumentReglementaire parent) {
        DocumentReglementaire bon = workflow.creer(2, m.getStructure(), m.getExercice(), m.getMontantTotal(), false);
        bon.setMouvement(m);
        bon.setDocumentParent(parent);
    }
}
