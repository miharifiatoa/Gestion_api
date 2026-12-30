package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.AuditAction;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.repository.CommandeLigneRepository;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.security.CurrentActeur;
import org.solohotseApi.service.MediaService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestController
@RequestMapping("/api/telechargements")
@RequiredArgsConstructor
@Tag(name = "Téléchargements", description = "Accès aux fichiers achetés")
public class TelechargementController {

    private final CommandeLigneRepository lignes;
    private final LicenceRepository licences;
    private final MediaService media;
    private final AuditTrailService audit;
    private final org.solohotseApi.service.TelechargementQuotaService quota;
    private final org.solohotseApi.i18n.Messages messages;

    public record Lien(String url, int expireEnSecondes) {}

    /**
     * Retourne une URL signée vers le fichier acheté.
     * <p>Exige une commande PAYEE appartenant à l'acteur courant pour ce média,
     * dans la limite du quota de téléchargements par acteur.</p>
     */
    @GetMapping("/{idMedia}")
    @Operation(summary = "Télécharger un média acheté")
    public Lien telecharger(@PathVariable Long idMedia) throws Exception {
        Long idActeur = CurrentActeur.requireId();

        // 0) Quota applicatif (429 au-delà du plafond par heure)
        quota.verifierEtReserver(idActeur);

        // 1) Trouver le code de licence payé
        String code = lignes.licencePayee(idActeur, idMedia)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, messages.t("erreur.telechargement.achat.requis")));

        // 2) Résoudre la variante (WEB, ORIGINAL…)
        Licence licence = licences.findById(code)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, messages.t("erreur.telechargement.licence.inconnue", code)));

        String variante = licence.getVariante();   // ex. WEB, ORIGINAL

        // 3) Audit
        audit.log(AuditAction.TELECHARGEMENT, "MEDIA", idMedia, code, true);

        // 4) URL signée (5 min, forcée en pièce jointe)
        String url = media.getSignedDownloadUrl(idMedia, variante);

        log.info("Téléchargement média #{} (licence {}) par acteur #{}", idMedia, code, idActeur);
        return new Lien(url, 300);
    }
}