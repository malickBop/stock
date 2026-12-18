package sn.masae.gcm.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import sn.masae.gcm.api.security.Habilitations.Fonctionnalite;
import sn.masae.gcm.domain.enums.Role;

import java.util.List;

/** Objets échangés par l'API des habilitations par profil (catalogue des fonctionnalités et retraits par rôle). */
public final class HabilitationDtos {

    private HabilitationDtos() {
    }

    public record Retrait(@NotNull Role role, @NotBlank String fonctionnalite) {
    }

    public record Matrice(List<Fonctionnalite> fonctionnalites, List<Role> roles, List<Retrait> retraits) {
    }
}
