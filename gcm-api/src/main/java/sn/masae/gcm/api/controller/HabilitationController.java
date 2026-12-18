package sn.masae.gcm.api.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import sn.masae.gcm.api.dto.HabilitationDtos.Matrice;
import sn.masae.gcm.api.dto.HabilitationDtos.Retrait;
import sn.masae.gcm.api.service.HabilitationService;

import java.util.List;
import java.util.Set;

/** Paramétrage par l'administrateur des fonctionnalités retirées à chaque profil, et droits de l'utilisateur connecté. */
@RestController
@RequestMapping("/api/habilitations")
@Tag(name = "Habilitations", description = "Opérations, états et modèles réglementaires désactivés par profil")
public class HabilitationController {

    private final HabilitationService habilitations;

    public HabilitationController(HabilitationService habilitations) {
        this.habilitations = habilitations;
    }

    @GetMapping
    public Matrice matrice() {
        return habilitations.matrice();
    }

    @PutMapping
    public Matrice enregistrer(@RequestBody List<@Valid Retrait> retraits) {
        return habilitations.enregistrer(retraits);
    }

    @GetMapping("/miennes")
    public Set<String> miennes() {
        return habilitations.miennes();
    }
}
