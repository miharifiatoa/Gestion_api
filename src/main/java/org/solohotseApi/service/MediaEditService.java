package org.solohotseApi.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.Media;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Objects;

/** Modification partielle (PATCH) des métadonnées d'un média. Le prix passe par TarifService (PUT /tarif). */
@Service
@RequiredArgsConstructor
public class MediaEditService {

    private final EntityManager em;
    private final AuditTrailService audit;
    private final org.solohotseApi.i18n.Messages messages;

    /** Champs à null = inchangés. */
    public record Patch(String titre, String description, String credit, Boolean estPublic,
                        Boolean contientPersonne, Boolean contientMineur, Boolean consentement) {}

    public record Res(Long idMedia, String titre, String description, String credit, Boolean estPublic,
                      Boolean contientPersonne, Boolean contientMineur, Boolean consentement,
                      LocalDateTime modifieLe) {}

    public record StatutRes(Long idMedia, Media.MediaStatut statut) {}

    /** Erreur métier avec son code HTTP (le contrôleur la convertit, sans dépendre du @ControllerAdvice global). */
    public static class EditException extends RuntimeException {
        private final HttpStatus status;
        public EditException(HttpStatus status, String message) { super(message); this.status = status; }
        public HttpStatus status() { return status; }
    }

    private EditException bad(String cle, Object... args) { return new EditException(HttpStatus.BAD_REQUEST, messages.t(cle, args)); }
    private static boolean yes(Boolean b) { return Boolean.TRUE.equals(b); }

    @Transactional
    public Res modifier(Long id, Patch p, Long idActeur, boolean admin) {
        Media m = em.find(Media.class, id);
        if (m == null || m.getSupprimeLe() != null) throw new EditException(HttpStatus.NOT_FOUND, messages.t("erreur.media.introuvable"));

        // Un contributeur ne modifie que ses propres médias ; un admin modère tout.
        if (!admin && (idActeur == null || !Objects.equals(m.getIdAuteur(), idActeur))) {
            throw new EditException(HttpStatus.FORBIDDEN, messages.t("erreur.media.modification.autres"));
        }

        if (p.titre() != null && !p.titre().isBlank()) {          // titre vide = inchangé
            String t = p.titre().trim();
            if (t.length() > 255) throw bad("erreur.media.titre.trop.long");
            m.setTitre(t);
        }
        if (p.description() != null) {
            String d = p.description().trim();
            if (d.length() > 5000) throw bad("erreur.media.description.trop.longue");
            m.setDescription(d.isEmpty() ? null : d);
        }
        if (p.credit() != null) {
            String c = p.credit().trim();
            if (c.length() > 255) throw bad("erreur.media.credit.trop.long");
            m.setCredit(c.isEmpty() ? null : c);
        }
        if (p.contientPersonne() != null) m.setContientPersonne(p.contientPersonne());
        if (p.contientMineur() != null)   m.setContientMineur(p.contientMineur());
        if (p.consentement() != null)     m.setConsentement(p.consentement());
        if (p.estPublic() != null)        m.setEstPublic(p.estPublic());

        // Cohérence : personnes/mineurs identifiables => pas de diffusion publique sans consentement
        if (yes(m.getEstPublic()) && (yes(m.getContientPersonne()) || yes(m.getContientMineur())) && !yes(m.getConsentement())) {
            throw bad("erreur.media.consentement.public");
        }

        m.setModifieLe(LocalDateTime.now());
        return new Res(m.getIdMedia(), m.getTitre(), m.getDescription(), m.getCredit(), m.getEstPublic(),
                m.getContientPersonne(), m.getContientMineur(), m.getConsentement(), m.getModifieLe());
    }

    /**
     * Modération : PRET (publier), REJETE, EN_ATTENTE (remise en file).
     * EN_TRAITEMENT et ECHEC sont réservés au pipeline de traitement.
     */
    @Transactional
    public StatutRes changerStatut(Long id, Media.MediaStatut cible) {
        Media m = em.find(Media.class, id);
        if (m == null || m.getSupprimeLe() != null) throw new EditException(HttpStatus.NOT_FOUND, messages.t("erreur.media.introuvable"));
        if (cible == null) throw bad("erreur.media.statut.requis");

        Media.MediaStatut actuel = m.getStatut();
        if (actuel == cible) return new StatutRes(id, actuel);
        if (!EnumSet.of(Media.MediaStatut.PRET, Media.MediaStatut.REJETE, Media.MediaStatut.EN_ATTENTE).contains(cible))
            throw bad("erreur.media.statut.manuel");
        if (actuel == Media.MediaStatut.EN_TRAITEMENT) throw bad("erreur.media.traitement.en.cours");

        if (cible == Media.MediaStatut.PRET) {
            if (actuel == Media.MediaStatut.ECHEC) throw bad("erreur.media.traitement.echoue");
            if (m.getFichiers() == null || m.getFichiers().isEmpty()) throw bad("erreur.media.aucun.fichier");
            if ((yes(m.getContientPersonne()) || yes(m.getContientMineur())) && !yes(m.getConsentement()))
                throw bad("erreur.media.consentement.manquant");
        }

        m.setStatut(cible);
        if (cible == Media.MediaStatut.REJETE) m.setEstPublic(false);
        m.setModifieLe(LocalDateTime.now());
        audit.log("MEDIA_STATUT", "MEDIA", id, actuel + " -> " + cible);
        return new StatutRes(id, cible);
    }
}