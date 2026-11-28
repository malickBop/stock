package sn.masae.gcm.domain.enums;

/**
 * Positions d'une commission de réception : le Président (ordonnateur délégué ou son représentant), le comptable des matières
 * et une personne ressource. SUPPLEANT et MEMBRE ne subsistent que pour l'historique des commissions antérieures.
 */
public enum RoleCommission {
    PRESIDENT,
    COMPTABLE_MATIERES,
    PERSONNE_RESSOURCE,
    SUPPLEANT,
    MEMBRE
}
