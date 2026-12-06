package sn.masae.gcm.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import sn.masae.gcm.api.dto.ReferentielDtos.*;
import sn.masae.gcm.api.security.SecuriteService;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;
import sn.masae.gcm.common.exception.NotFoundException;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.Role;
import sn.masae.gcm.domain.enums.RoleCommission;
import sn.masae.gcm.domain.repository.CommissionRepository;

import java.util.*;

/**
 * Commissions annuelles par structure : trois membres — le Président (ordonnateur délégué ou son représentant),
 * le comptable des matières du service et une personne ressource.
 */
@Service
@Transactional
public class CommissionService {

    private final CommissionRepository commissions;
    private final ReferentielService referentiel;
    private final ActeurService acteurs;
    private final IncompatibiliteValidator validator;
    private final SecuriteService securite;
    private final AuditService audit;
    private final PieceJointeService ged;

    public CommissionService(CommissionRepository commissions, ReferentielService referentiel, ActeurService acteurs,
                             IncompatibiliteValidator validator, SecuriteService securite, AuditService audit, PieceJointeService ged) {
        this.ged = ged;
        this.commissions = commissions;
        this.referentiel = referentiel;
        this.acteurs = acteurs;
        this.validator = validator;
        this.securite = securite;
        this.audit = audit;
    }

    /** Vérifie la composition : exactement 1 Président, 1 comptable des matières, 1 personne ressource, sans doublon. */
    public static List<String> anomaliesComposition(Collection<RoleCommission> roles, Collection<Long> acteurIds) {
        List<String> a = new ArrayList<>();
        Map<RoleCommission, String> attendus = new LinkedHashMap<>();
        attendus.put(RoleCommission.PRESIDENT, "Un Président (ordonnateur délégué ou son représentant)");
        attendus.put(RoleCommission.COMPTABLE_MATIERES, "Le comptable des matières");
        attendus.put(RoleCommission.PERSONNE_RESSOURCE, "Une personne ressource");
        attendus.forEach((r, lib) -> {
            long n = roles.stream().filter(x -> x == r).count();
            if (n != 1) a.add(lib + " est requis (trouvé : " + n + ")");
        });
        if (roles.size() != 3) a.add("La commission compte exactement trois membres (trouvé : " + roles.size() + ")");
        if (new HashSet<>(acteurIds).size() != acteurIds.size()) a.add("Un même acteur ne peut occuper deux positions");
        return a;
    }

    public static boolean complete(Commission c) {
        return anomaliesComposition(c.getMembres().stream().map(CommissionMembre::getRoleCommission).toList(),
                c.getMembres().stream().map(m -> m.getActeur().getId()).toList()).isEmpty();
    }

    @Transactional(readOnly = true)
    public List<CommissionDto> lister(Integer annee) {
        Exercice e = annee == null ? referentiel.exerciceCourant() : referentiel.exercice(annee);
        Set<Long> p = securite.perimetre();
        return commissions.findByExerciceId(e.getId()).stream().filter(c -> p.contains(c.getStructure().getId()))
                .map(c -> CommissionDto.of(c, complete(c))).toList();
    }

    public CommissionDto enregistrer(CommissionRequest r) {
        return enregistrer(r, null);
    }

    /** Enregistre la composition et, le cas échéant, la décision de nomination dans la même transaction. */
    public CommissionDto enregistrer(CommissionRequest r, MultipartFile decision) {
        securite.exiger(Role.ADMIN, Role.ORDONNATEUR_PRINCIPAL, Role.ORDONNATEUR_DELEGUE, Role.ORDONNATEUR_SECONDAIRE);
        Structure s = referentiel.structure(r.structureId());
        securite.verifierPerimetre(s.getId());
        Exercice e = referentiel.exerciceOuvert(r.exercice());
        List<String> anomalies = anomaliesComposition(r.membres().stream().map(MembreRequest::roleCommission).toList(),
                r.membres().stream().map(MembreRequest::acteurId).toList());
        if (!anomalies.isEmpty()) {
            throw new BusinessException(ErrorCode.COMMISSION_INCOMPLETE, "Composition de la commission invalide", anomalies);
        }
        Commission c = commissions.findByStructureIdAndExerciceId(s.getId(), e.getId()).orElseGet(Commission::new);
        Set<String> avant = composition(c.getMembres().stream().map(m -> m.getRoleCommission() + ":" + m.getActeur().getId()).toList());
        if (!avant.equals(composition(r.membres().stream().map(m -> m.roleCommission() + ":" + m.acteurId()).toList()))) {
            joindre(c, null);
        }
        c.setStructure(s);
        c.setExercice(e);
        c.setReferenceDecision(r.referenceDecision());
        c.setDateDecision(r.dateDecision());
        c.getMembres().clear();
        if (c.getId() != null) {
            commissions.saveAndFlush(c);
        }
        int rang = 1;
        List<MembreRequest> ordonnes = new ArrayList<>(r.membres());
        ordonnes.sort(Comparator.comparing(MembreRequest::roleCommission));
        for (MembreRequest m : ordonnes) {
            Acteur a = acteurs.acteur(m.acteurId());
            validator.verifierMembreCommission(a, s, m.roleCommission());
            CommissionMembre cm = new CommissionMembre();
            cm.setCommission(c);
            cm.setActeur(a);
            cm.setRoleCommission(m.roleCommission());
            cm.setRang(rang++);
            c.getMembres().add(cm);
        }
        commissions.save(c);
        audit.tracer("COMMISSION", "Commission", c.getId(), s.getCode(), "Exercice " + e.getAnnee());
        if (decision != null && !decision.isEmpty()) {
            joindreDecision(c, decision);
        }
        return CommissionDto.of(c, true);
    }

    private static Set<String> composition(List<String> membres) {
        return new HashSet<>(membres);
    }

    /** Une décision ne vaut que pour la composition qu'elle nomme : elle est retirée quand les membres changent. */
    private static void joindre(Commission c, PieceJointeService.FichierStocke f) {
        c.setDecisionNomFichier(f == null ? null : f.nom());
        c.setDecisionContentType(f == null ? null : f.contentType());
        c.setDecisionSha256(f == null ? null : f.sha256());
        c.setDecisionChemin(f == null ? null : f.chemin());
    }

    private void joindreDecision(Commission c, MultipartFile fichier) {
        PieceJointeService.FichierStocke f = ged.stocker(fichier, c.getStructure().getCode());
        joindre(c, f);
        if (c.getReferenceDecision() == null || c.getReferenceDecision().isBlank()) c.setReferenceDecision(f.nom());
        audit.tracer("DECISION_COMMISSION", "Commission", c.getId(), c.getStructure().getCode(), f.nom() + " sha256=" + f.sha256());
    }

    /** Joint (ou remplace) la décision de nomination scannée : PDF, JPEG ou PNG, contrôlé et empreint dans la GED. */
    public CommissionDto deposerDecision(Long id, MultipartFile fichier) {
        securite.exiger(Role.ADMIN, Role.ORDONNATEUR_PRINCIPAL, Role.ORDONNATEUR_DELEGUE, Role.ORDONNATEUR_SECONDAIRE);
        Commission c = commissions.findById(id).orElseThrow(() -> new NotFoundException("Commission", id));
        securite.verifierPerimetre(c.getStructure().getId());
        referentiel.exerciceOuvert(c.getExercice().getAnnee());
        joindreDecision(c, fichier);
        return CommissionDto.of(c, complete(c));
    }

    @Transactional(readOnly = true)
    public Commission avecDecision(Long id) {
        Commission c = commissions.findById(id).orElseThrow(() -> new NotFoundException("Commission", id));
        securite.verifierPerimetre(c.getStructure().getId());
        if (c.getDecisionChemin() == null) throw new NotFoundException("Décision de la commission", id);
        return c;
    }

    @Transactional(readOnly = true)
    public byte[] contenuDecision(Commission c) {
        return ged.lire(c.getDecisionChemin(), c.getDecisionSha256(), c.getDecisionNomFichier());
    }

    /** Commission complète exigée (réception au-delà du seuil, réforme, recensement). */
    @Transactional(readOnly = true)
    public Commission commissionComplete(Structure s, Exercice e) {
        Commission c = commissions.findByStructureIdAndExerciceId(s.getId(), e.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMISSION_INCOMPLETE,
                        "Aucune commission n'est désignée pour " + s.getCode() + " au titre de l'exercice " + e.getAnnee()
                                + " : constituez-la dans Référentiels > Commissions de réception"));
        if (!complete(c)) {
            throw new BusinessException(ErrorCode.COMMISSION_INCOMPLETE, "La commission de " + s.getCode() + " est incomplète : reconstituez-la dans Référentiels > Commissions de réception",
                    anomaliesComposition(c.getMembres().stream().map(CommissionMembre::getRoleCommission).toList(),
                            c.getMembres().stream().map(m -> m.getActeur().getId()).toList()));
        }
        return c;
    }

    @Transactional(readOnly = true)
    public Optional<Commission> commission(Structure s, Exercice e) {
        return commissions.findByStructureIdAndExerciceId(s.getId(), e.getId());
    }
}
