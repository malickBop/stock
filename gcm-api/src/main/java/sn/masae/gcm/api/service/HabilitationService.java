package sn.masae.gcm.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.masae.gcm.api.dto.HabilitationDtos.Matrice;
import sn.masae.gcm.api.dto.HabilitationDtos.Retrait;
import sn.masae.gcm.api.security.Habilitations;
import sn.masae.gcm.api.security.SecuriteService;
import sn.masae.gcm.api.security.UtilisateurCourant;
import sn.masae.gcm.common.exception.AccessDeniedBusinessException;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;
import sn.masae.gcm.domain.entity.HabilitationRetiree;
import sn.masae.gcm.domain.enums.Role;
import sn.masae.gcm.domain.repository.HabilitationRetireeRepository;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Habilitations par profil : l'administrateur désactive des opérations, des états ou des modèles réglementaires pour un rôle.
 * Un utilisateur qui cumule plusieurs rôles garde une fonctionnalité dès qu'un de ses rôles la conserve.
 */
@Service
@Transactional(readOnly = true)
public class HabilitationService {

    private final HabilitationRetireeRepository retraits;
    private final SecuriteService securite;
    private final AuditService audit;

    public HabilitationService(HabilitationRetireeRepository retraits, SecuriteService securite, AuditService audit) {
        this.retraits = retraits;
        this.securite = securite;
        this.audit = audit;
    }

    public Matrice matrice() {
        securite.exiger(Role.ADMIN);
        return new Matrice(Habilitations.CATALOGUE, rolesParametrables(),
                retraits.findAll().stream().map(r -> new Retrait(r.getRole(), r.getFonctionnalite())).toList());
    }

    @Transactional
    public Matrice enregistrer(List<Retrait> demandes) {
        securite.exiger(Role.ADMIN);
        Set<Retrait> voulus = new LinkedHashSet<>();
        for (Retrait r : demandes) {
            if (r.role() == Role.ADMIN) {
                throw new BusinessException(ErrorCode.VALIDATION, "Les droits de l'administrateur ne peuvent pas être restreints");
            }
            if (!Habilitations.CODES.contains(r.fonctionnalite())) {
                throw new BusinessException(ErrorCode.VALIDATION, "Fonctionnalité inconnue : " + r.fonctionnalite());
            }
            voulus.add(r);
        }
        List<HabilitationRetiree> existants = retraits.findAll();
        Set<Retrait> actuels = new HashSet<>();
        for (HabilitationRetiree h : existants) {
            Retrait r = new Retrait(h.getRole(), h.getFonctionnalite());
            if (voulus.contains(r)) actuels.add(r);
            else retraits.delete(h);
        }
        retraits.flush();
        voulus.stream().filter(r -> !actuels.contains(r)).forEach(r -> retraits.save(new HabilitationRetiree(r.role(), r.fonctionnalite())));
        audit.tracer("MODIFICATION", "Habilitations", null, null, voulus.size() + " fonctionnalité(s) désactivée(s) : "
                + voulus.stream().map(r -> r.role() + "/" + r.fonctionnalite()).collect(Collectors.joining(", ")));
        return matrice();
    }

    /** Codes des fonctionnalités actives pour l'utilisateur connecté. */
    public Set<String> miennes() {
        UtilisateurCourant u = securite.courant();
        List<HabilitationRetiree> tous = retraits.findAll();
        return Habilitations.CODES.stream().filter(c -> autorise(u, c, tous)).collect(Collectors.toCollection(TreeSet::new));
    }

    public void exiger(String code) {
        if (code == null) return;
        if (!autorise(securite.courant(), code)) {
            String libelle = Habilitations.CATALOGUE.stream().filter(f -> f.code().equals(code)).findFirst()
                    .map(Habilitations.Fonctionnalite::libelle).orElse(code);
            throw new AccessDeniedBusinessException("« " + libelle + " » est désactivé pour votre profil par l'administrateur");
        }
    }

    public void exigerModele(int numero) {
        exiger(Habilitations.modele(numero));
    }

    public boolean modeleAutorise(int numero) {
        return autorise(securite.courant(), Habilitations.modele(numero));
    }

    private boolean autorise(UtilisateurCourant u, String code) {
        return u.a(Role.ADMIN) || autorise(u, code, retraits.findAll());
    }

    private static boolean autorise(UtilisateurCourant u, String code, List<HabilitationRetiree> tous) {
        if (u.a(Role.ADMIN)) return true;
        Set<Role> retires = tous.stream().filter(r -> r.getFonctionnalite().equals(code))
                .map(HabilitationRetiree::getRole).collect(Collectors.toSet());
        return u.roles().stream().anyMatch(r -> !retires.contains(r));
    }

    private static List<Role> rolesParametrables() {
        return Arrays.stream(Role.values()).filter(r -> r != Role.ADMIN).toList();
    }
}
