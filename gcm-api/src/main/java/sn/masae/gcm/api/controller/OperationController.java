package sn.masae.gcm.api.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import sn.masae.gcm.api.dto.ImmeubleDtos.*;
import sn.masae.gcm.api.dto.OperationDtos.*;
import sn.masae.gcm.api.security.Habilitations;
import sn.masae.gcm.api.service.*;
import sn.masae.gcm.domain.enums.TypeImmeuble;

import java.util.List;

/** Autres opérations : recensement, réforme, certificats administratifs et patrimoine immobilier. */
@RestController
@RequestMapping("/api")
@Tag(name = "Autres opérations", description = "Recensement, réforme, certificats administratifs, immobilier")
public class OperationController {

    private final RecensementService recensements;
    private final ReformeService reformes;
    private final CertificatService certificats;
    private final ImmeubleService immeubles;
    private final HabilitationService habilitations;

    public OperationController(RecensementService recensements, ReformeService reformes, CertificatService certificats, ImmeubleService immeubles,
                               HabilitationService habilitations) {
        this.habilitations = habilitations;
        this.recensements = recensements;
        this.reformes = reformes;
        this.certificats = certificats;
        this.immeubles = immeubles;
    }

    @GetMapping("/recensements")
    public List<RecensementDto> recensements(@RequestParam(required = false) Long structureId, @RequestParam(required = false) Integer exercice) {
        habilitations.exiger(Habilitations.VOIR_RECENSEMENTS);
        return recensements.lister(structureId, exercice);
    }

    @GetMapping("/recensements/{id}")
    public RecensementDto recensement(@PathVariable Long id) {
        habilitations.exiger(Habilitations.VOIR_RECENSEMENTS);
        return recensements.lire(id);
    }

    @PostMapping("/recensements")
    public RecensementDto ouvrir(@Valid @RequestBody RecensementRequest r) {
        habilitations.exiger(Habilitations.OP_RECENSEMENT);
        return recensements.ouvrir(r);
    }

    @PutMapping("/recensements/{id}/comptages")
    public RecensementDto comptages(@PathVariable Long id, @RequestBody List<@Valid ComptageRequest> r) {
        habilitations.exiger(Habilitations.OP_RECENSEMENT);
        return recensements.saisirComptages(id, r);
    }

    @PostMapping("/recensements/{id}/cloturer")
    public RecensementDto cloturer(@PathVariable Long id) {
        habilitations.exiger(Habilitations.OP_RECENSEMENT);
        return recensements.cloturerComptage(id);
    }

    @GetMapping("/reformes")
    public List<ReformeDto> reformes(@RequestParam(required = false) Long structureId, @RequestParam(required = false) Integer exercice) {
        habilitations.exiger(Habilitations.VOIR_REFORMES);
        return reformes.lister(structureId, exercice);
    }

    @GetMapping("/reformes/{id}")
    public ReformeDto reforme(@PathVariable Long id) {
        habilitations.exiger(Habilitations.VOIR_REFORMES);
        return reformes.lire(id);
    }

    @PostMapping("/reformes")
    public ReformeDto proposer(@Valid @RequestBody ReformeRequest r) {
        habilitations.exiger(Habilitations.OP_REFORME);
        return reformes.proposer(r);
    }

    @PostMapping("/reformes/{id}/executer")
    public ReformeDto executer(@PathVariable Long id, @Valid @RequestBody ExecutionReformeRequest r) {
        habilitations.exiger(Habilitations.OP_REFORME);
        return reformes.executer(id, r);
    }

    @GetMapping("/certificats")
    public List<CertificatDto> certificats(@RequestParam(required = false) Long structureId, @RequestParam(required = false) Integer exercice) {
        habilitations.exiger(Habilitations.VOIR_CERTIFICATS);
        return certificats.lister(structureId, exercice);
    }

    @PostMapping("/certificats")
    public CertificatDto creerCertificat(@Valid @RequestBody CertificatRequest r) {
        habilitations.exiger(Habilitations.OP_CERTIFICAT);
        return certificats.creer(r);
    }

    @GetMapping("/immeubles")
    public List<ImmeubleDto> immeubles(@RequestParam(required = false) Long structureId, @RequestParam(required = false) TypeImmeuble type) {
        habilitations.exiger(Habilitations.VOIR_IMMEUBLES);
        return immeubles.lister(structureId, type);
    }

    @PostMapping("/immeubles")
    public ImmeubleDto creerImmeuble(@Valid @RequestBody ImmeubleRequest r) {
        habilitations.exiger(Habilitations.OP_IMMEUBLE);
        return immeubles.enregistrer(null, r);
    }

    @PutMapping("/immeubles/{id}")
    public ImmeubleDto modifierImmeuble(@PathVariable Long id, @Valid @RequestBody ImmeubleRequest r) {
        habilitations.exiger(Habilitations.OP_IMMEUBLE);
        return immeubles.enregistrer(id, r);
    }
}
