package org.solohotseApi.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Orchestration du quota de téléchargements par acteur (429 au-delà du plafond).
 * Délègue le comptage à {@link TelechargementCompteur} (mémoire par défaut,
 * Redis si {@code app.telechargement.compteur=redis}) et construit la réponse
 * internationalisée : le contrat {@code {message}} reste en français.
 *
 * <p>Dégradation : si le compteur Redis est momentanément joignable mais
 * échoue, le téléchargement est AUTORISÉ (disponibilité prioritaire) et
 * l'incident est journalisé — le quota n'est pas appliqué pendant l'incident.</p>
 */
@Slf4j
@Service
public class TelechargementQuotaService {

    private final TelechargementCompteur compteur;
    private final org.solohotseApi.i18n.Messages messages;
    private final int maxParHeure;

    public TelechargementQuotaService(
            TelechargementCompteur compteur,
            org.solohotseApi.i18n.Messages messages,
            @Value("${app.telechargement.max-par-heure:60}") int maxParHeure) {
        this.compteur = compteur;
        this.messages = messages;
        this.maxParHeure = Math.max(1, maxParHeure);
    }

    /**
     * Vérifie le quota de l'acteur pour la fenêtre courante et réserve un
     * téléchargement. Lève 429 si le plafond est atteint.
     */
    public void verifierEtReserver(Long idActeur) {
        if (idActeur == null) return;
        boolean autorise;
        try {
            autorise = compteur.essayerReserver(idActeur);
        } catch (org.springframework.data.redis.RedisConnectionFailureException
                 | org.springframework.data.redis.RedisSystemException e) {
            log.warn("Compteur de quota indisponible ({}) : téléchargement autorisé sans quota", e.toString());
            return;
        }
        if (!autorise) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    messages.t("erreur.quota.telechargement", maxParHeure));
        }
    }

    /** Nombre de téléchargements restants pour l'acteur dans la fenêtre courante (diagnostic/tests). */
    public int restants(Long idActeur) {
        try {
            return compteur.restants(idActeur);
        } catch (org.springframework.data.redis.RedisConnectionFailureException
                 | org.springframework.data.redis.RedisSystemException e) {
            log.warn("Compteur de quota indisponible ({}) : lecture impossible, plafond complet supposé", e.toString());
            return maxParHeure;
        }
    }
}
