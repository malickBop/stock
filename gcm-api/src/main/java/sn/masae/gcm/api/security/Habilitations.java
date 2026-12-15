package sn.masae.gcm.api.security;

import sn.masae.gcm.api.workflow.ModelesReglementaires;
import sn.masae.gcm.domain.enums.SousTypeMouvement;
import sn.masae.gcm.domain.enums.TypeMouvement;

import java.util.*;

/**
 * Catalogue des opérations, états et modèles réglementaires que l'administrateur peut désactiver par profil.
 * Une désactivation restreint les droits prévus par les règles de gestion ; elle n'en ajoute jamais.
 */
public final class Habilitations {

    public record Fonctionnalite(String code, String groupe, String libelle) {
    }

    public static final String OP_RECEPTION = "OP_RECEPTION";
    public static final String OP_DON = "OP_DON";
    public static final String OP_TRANSFERT_RECU = "OP_TRANSFERT_RECU";
    public static final String OP_AFFECTATION = "OP_AFFECTATION";
    public static final String OP_REPRISE_DETENTEUR = "OP_REPRISE_DETENTEUR";
    public static final String OP_MUTATION = "OP_MUTATION";
    public static final String OP_SORTIE_DEFINITIVE = "OP_SORTIE_DEFINITIVE";
    public static final String OP_SORTIE_PROVISOIRE = "OP_SORTIE_PROVISOIRE";
    public static final String OP_RETOUR = "OP_RETOUR";
    public static final String OP_RECENSEMENT = "OP_RECENSEMENT";
    public static final String OP_REFORME = "OP_REFORME";
    public static final String OP_CERTIFICAT = "OP_CERTIFICAT";
    public static final String OP_IMMEUBLE = "OP_IMMEUBLE";
    public static final String VOIR_CIRCUITS = "VOIR_CIRCUITS";
    public static final String VOIR_ENTREES = "VOIR_ENTREES";
    public static final String VOIR_INTERNES = "VOIR_INTERNES";
    public static final String VOIR_SORTIES = "VOIR_SORTIES";
    public static final String VOIR_EXISTANT = "VOIR_EXISTANT";
    public static final String VOIR_RECENSEMENTS = "VOIR_RECENSEMENTS";
    public static final String VOIR_REFORMES = "VOIR_REFORMES";
    public static final String VOIR_CERTIFICATS = "VOIR_CERTIFICATS";
    public static final String VOIR_IMMEUBLES = "VOIR_IMMEUBLES";
    public static final String ETAT_LIVRE_JOURNAL = "ETAT_LIVRE_JOURNAL";
    public static final String ETAT_REDDITION = "ETAT_REDDITION";
    public static final String ETAT_REPRISE = "ETAT_REPRISE";

    private static final String CONSULTATION = "Consultation des modules";
    private static final String OPERATIONS = "Saisie des opérations";
    private static final String AUTRES = "Autres opérations";
    private static final String ETATS = "États";
    private static final String MODELES = "Modèles réglementaires";

    public static final List<Fonctionnalite> CATALOGUE;
    public static final Set<String> CODES;

    static {
        List<Fonctionnalite> l = new ArrayList<>(List.of(
                new Fonctionnalite(VOIR_CIRCUITS, CONSULTATION, "Circuits de validation"),
                new Fonctionnalite(VOIR_ENTREES, CONSULTATION, "Opérations d'entrée"),
                new Fonctionnalite(VOIR_INTERNES, CONSULTATION, "Mouvements internes"),
                new Fonctionnalite(VOIR_SORTIES, CONSULTATION, "Opérations de sortie et sorties provisoires en cours"),
                new Fonctionnalite(VOIR_EXISTANT, CONSULTATION, "Existant (liste des biens et fiches de stock)"),
                new Fonctionnalite(VOIR_RECENSEMENTS, CONSULTATION, "Recensements"),
                new Fonctionnalite(VOIR_REFORMES, CONSULTATION, "Réformes"),
                new Fonctionnalite(VOIR_CERTIFICATS, CONSULTATION, "Certificats administratifs"),
                new Fonctionnalite(VOIR_IMMEUBLES, CONSULTATION, "Patrimoine immobilier"),
                new Fonctionnalite(OP_RECEPTION, OPERATIONS, "Réception (achat)"),
                new Fonctionnalite(OP_DON, OPERATIONS, "Don, legs, production"),
                new Fonctionnalite(OP_TRANSFERT_RECU, OPERATIONS, "Transfert reçu"),
                new Fonctionnalite(OP_AFFECTATION, OPERATIONS, "Affectation"),
                new Fonctionnalite(OP_REPRISE_DETENTEUR, OPERATIONS, "Reprise d'un bien affecté"),
                new Fonctionnalite(OP_MUTATION, OPERATIONS, "Mutation"),
                new Fonctionnalite(OP_SORTIE_DEFINITIVE, OPERATIONS, "Sortie définitive"),
                new Fonctionnalite(OP_SORTIE_PROVISOIRE, OPERATIONS, "Sortie provisoire"),
                new Fonctionnalite(OP_RETOUR, OPERATIONS, "Retour de sortie provisoire"),
                new Fonctionnalite(OP_RECENSEMENT, AUTRES, "Recensement (inventaire)"),
                new Fonctionnalite(OP_REFORME, AUTRES, "Réforme"),
                new Fonctionnalite(OP_CERTIFICAT, AUTRES, "Certificats administratifs"),
                new Fonctionnalite(OP_IMMEUBLE, AUTRES, "Patrimoine immobilier"),
                new Fonctionnalite(ETAT_LIVRE_JOURNAL, ETATS, "Livre-journal, grand-livre et balance"),
                new Fonctionnalite(ETAT_REDDITION, ETATS, "Reddition des comptes"),
                new Fonctionnalite(ETAT_REPRISE, ETATS, "Reprise des états antérieurs")));
        ModelesReglementaires.TITRES.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> l.add(new Fonctionnalite(modele(e.getKey()), MODELES, "Modèle n°" + e.getKey() + " — " + e.getValue())));
        CATALOGUE = List.copyOf(l);
        CODES = CATALOGUE.stream().map(Fonctionnalite::code).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private Habilitations() {
    }

    public static String modele(int numero) {
        return String.format("MODELE_%02d", numero);
    }

    /** Module de consultation dont relève un mouvement. */
    public static String consultation(TypeMouvement type) {
        return switch (type) {
            case ENTREE -> VOIR_ENTREES;
            case AFFECTATION, REPRISE, MUTATION -> VOIR_INTERNES;
            case SORTIE_DEFINITIVE, SORTIE_PROVISOIRE, RETOUR -> VOIR_SORTIES;
        };
    }

    /** Opération saisie correspondant à un mouvement ; null pour les mouvements générés par la plateforme. */
    public static String operation(TypeMouvement type, SousTypeMouvement sousType) {
        return switch (type) {
            case ENTREE -> switch (sousType) {
                case ACHAT -> OP_RECEPTION;
                case DON, LEGS, PRODUCTION -> OP_DON;
                case TRANSFERT_RECU -> OP_TRANSFERT_RECU;
                default -> null;
            };
            case AFFECTATION -> OP_AFFECTATION;
            case REPRISE -> OP_REPRISE_DETENTEUR;
            case MUTATION -> OP_MUTATION;
            case SORTIE_DEFINITIVE -> OP_SORTIE_DEFINITIVE;
            case SORTIE_PROVISOIRE -> OP_SORTIE_PROVISOIRE;
            case RETOUR -> OP_RETOUR;
        };
    }
}
