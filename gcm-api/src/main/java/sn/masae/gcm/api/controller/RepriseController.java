package sn.masae.gcm.api.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import sn.masae.gcm.api.dto.RepriseDtos.*;
import sn.masae.gcm.api.security.Habilitations;
import sn.masae.gcm.api.service.HabilitationService;
import sn.masae.gcm.api.service.RepriseService;
import sn.masae.gcm.domain.entity.RepriseEtat;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Reprise des états antérieurs : import d'un classeur Excel, lecture des tableaux, aperçu puis intégration à l'existant. */
@RestController
@RequestMapping("/api/reprises")
@Tag(name = "Reprise des états antérieurs", description = "Import des classeurs tenus avant la plateforme et intégration à l'existant")
public class RepriseController {

    private final RepriseService reprises;
    private final HabilitationService habilitations;

    public RepriseController(RepriseService reprises, HabilitationService habilitations) {
        this.habilitations = habilitations;
        this.reprises = reprises;
    }

    @GetMapping
    public List<RepriseDto> lister() {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        return reprises.lister();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RepriseDto deposer(@RequestPart MultipartFile fichier, @RequestParam Long structureId) {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        return reprises.deposer(fichier, structureId);
    }

    @GetMapping("/{id}")
    public RepriseDto lire(@PathVariable Long id) {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        return reprises.lire(id);
    }

    @PostMapping("/{id}/apercu")
    public ApercuDto apercu(@PathVariable Long id, @Valid @RequestBody RepriseConfig config) {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        return reprises.apercu(id, config);
    }

    @PostMapping("/{id}/integration")
    public RepriseDto integrer(@PathVariable Long id, @Valid @RequestBody RepriseConfig config) {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        return reprises.integrer(id, config);
    }

    @GetMapping("/{id}/fichier")
    public ResponseEntity<byte[]> fichier(@PathVariable Long id) {
        habilitations.exiger(Habilitations.ETAT_REPRISE);
        RepriseEtat r = reprises.reprise(id);
        byte[] data = reprises.contenu(r);
        String type = data.length > 1 && data[0] == 'P' && data[1] == 'K'
                ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" : "application/vnd.ms-excel";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(r.getNomFichier(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-SHA256", r.getSha256()).body(data);
    }
}
