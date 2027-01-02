package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.notification.NotificationDto;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.Notification;
import org.solohotseApi.repository.NotificationRepository;
import org.solohotseApi.security.Roles;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repo;

    // ═══════════════════════════════════════════════════════════════════
    // FABRIQUES TYPÉES — un point d'entrée par événement métier
    // ═══════════════════════════════════════════════════════════════════

    /** Un média a été déposé et attend la validation d'un administrateur. */
    @Transactional
    public void mediaSoumis(Media media, String auteurNom) {
        String titre = "Nouveau média à valider : « " + (media.getTitre() != null ? media.getTitre() : "sans titre") + " »";
        String message = String.join("\n",
                "Auteur : " + (auteurNom != null ? auteurNom : "—"),
                "Type : " + media.getTypeMedia(),
                "Taille : " + tailleLisible(media.getFichiers().isEmpty() ? null
                        : media.getFichiers().get(0).getTailleOctets()),
                "",
                "Le média attend votre validation. Une fois validé, le pipeline de traitement"
                        + " (hash, antivirus, EXIF, variantes) sera lancé automatiquement."
        );
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_SOUMIS)
                .audience(Notification.Audience.ADMIN)
                .titre(titre)
                .message(message)
                .apercu("Média « " + titre(media) + " » (" + media.getTypeMedia() + ") à valider.")
                .categorie("media-soumis")
                .priorite(Notification.Priorite.HAUTE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .idActeurSource(media.getIdAuteur())
                .lien("/admin?tab=media&statut=EN_ATTENTE_VALIDATION&id=" + media.getIdMedia())
                .cleRegroupement("media-soumis")
                .build());
    }

    /** Un média a été validé par un administrateur. */
    @Transactional
    public void mediaValide(Media media, Long idAdmin, String commentaire) {
        String message = "Le média « " + titre(media) + " » a été validé par un administrateur."
                + "\nLe traitement (hash, antivirus, EXIF, variantes) est en cours."
                + (commentaire != null && !commentaire.isBlank() ? "\n\nNote de l'admin : " + commentaire : "");
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_VALIDE)
                .idDestinataire(media.getIdAuteur())
                .titre("Votre média est validé")
                .message(message)
                .apercu("« " + titre(media) + " » validé, traitement en cours.")
                .categorie("media-valide")
                .priorite(Notification.Priorite.NORMALE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .idActeurSource(idAdmin)
                .lien("/profil?tab=publications&id=" + media.getIdMedia())
                .build());
    }

    /** Un média a été rejeté par un administrateur. */
    @Transactional
    public void mediaRejete(Media media, Long idAdmin, String motif) {
        String message = "Le média « " + titre(media) + " » a été rejeté par un administrateur."
                + (motif != null && !motif.isBlank() ? "\n\nMotif : " + motif : "");
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_REJETE)
                .idDestinataire(media.getIdAuteur())
                .titre("Votre média a été rejeté")
                .message(message)
                .apercu("« " + titre(media) + " » rejeté. Motif : " + (motif != null ? tronq(motif, 100) : "non précisé"))
                .categorie("media-rejete")
                .priorite(Notification.Priorite.HAUTE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .idActeurSource(idAdmin)
                .lien("/profil?tab=publications&id=" + media.getIdMedia())
                .build());
    }

    /** Le pipeline de traitement d'un média est terminé. */
    @Transactional
    public void mediaPret(Media media) {
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_PRET)
                .idDestinataire(media.getIdAuteur())
                .titre("Votre média est prêt")
                .message("Le média « " + titre(media) + " » a terminé son traitement et est maintenant disponible.")
                .apercu("« " + titre(media) + " » prêt et publié.")
                .categorie("media-pret")
                .priorite(Notification.Priorite.BASSE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .lien("/profil?tab=publications&id=" + media.getIdMedia())
                .build());
    }

    /** Le pipeline a échoué. */
    @Transactional
    public void mediaEchec(Media media, int nbEchecs) {
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_ECHEC)
                .idDestinataire(media.getIdAuteur())
                .titre("Le traitement de votre média a échoué")
                .message(nbEchecs + " étape(s) ont échoué pour le média « " + titre(media) + " ». "
                        + "Contactez un administrateur pour plus de détails.")
                .apercu("« " + titre(media) + " » : " + nbEchecs + " étape(s) en échec.")
                .categorie("media-echec")
                .priorite(Notification.Priorite.HAUTE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .build());
    }

    /** Un média a été supprimé (logique). */
    @Transactional
    public void mediaSupprime(Media media, Long idAdmin) {
        creer(Notification.builder()
                .type(Notification.Type.MEDIA_SUPPRIME)
                .idDestinataire(media.getIdAuteur())
                .titre("Votre média a été supprimé")
                .message("Le média « " + titre(media) + " » a été supprimé.")
                .categorie("media-supprime")
                .priorite(Notification.Priorite.NORMALE)
                .ressourceType("MEDIA")
                .ressourceId(media.getIdMedia())
                .idActeurSource(idAdmin)
                .build());
    }

    /** Un média a été ajouté à une série (par auto-rattachement ou manuellement). */
    @Transactional
    public void serieAjout(Long idSerie, String serieTitre, Media media, String origine) {
        creer(Notification.builder()
                .type(Notification.Type.SERIE_AJOUT)
                .idDestinataire(media.getIdAuteur())
                .titre("Média ajouté à une série")
                .message("Votre média « " + titre(media) + " » a été ajouté à la série « " + serieTitre + " »"
                        + ("AUTO".equals(origine) ? " (automatiquement, par GPS)." : "."))
                .apercu("« " + titre(media) + " » → série « " + serieTitre + " »")
                .categorie("serie-ajout")
                .priorite(Notification.Priorite.BASSE)
                .ressourceType("SERIE")
                .ressourceId(idSerie)
                .build());
    }

    /** Notification système générique (broadcast). */
    @Transactional
    public void systeme(String titre, String message, Notification.Priorite priorite) {
        creer(Notification.builder()
                .type(Notification.Type.SYSTEME)
                .audience(Notification.Audience.TOUS)
                .titre(titre)
                .message(message)
                .categorie("systeme")
                .priorite(priorite)
                .build());
    }

    // ═══════════════════════════════════════════════════════════════════
    // CRUD / lecture
    // ═══════════════════════════════════════════════════════════════════

    @Transactional
    public NotificationDto creer(Notification n) {
        return NotificationDto.from(repo.save(n));
    }

    /** Corps accepté par POST /api/notifications (staff NOTIFICATION_WRITE). */
    public record CreationDemande(String type, Long idDestinataire, String audience,
                                  String titre, String message, String categorie,
                                  String lien, String ressourceType, Long ressourceId) {}

    /**
     * F-09 : création exposée au staff. {@code idDestinataire} présent →
     * notification DIRECTE à cet acteur ; sinon {@code audience} OBLIGATOIRE
     * (ADMIN|TOUS) — jamais de défaut TOUS implicite (une diffusion large ne
     * doit jamais être le résultat d'un oubli). Type/audience inconnus ou
     * audience absente → IllegalArgumentException (400).
     */
    @Transactional
    public NotificationDto creerDepuis(CreationDemande b) {
        if (b.titre() == null || b.titre().isBlank() || b.message() == null || b.message().isBlank()) {
            throw new IllegalArgumentException("titre et message requis");
        }
        Notification.Type type;
        try {
            type = Notification.Type.valueOf(b.type());
        } catch (Exception e) {
            throw new IllegalArgumentException("type de notification inconnu : " + b.type());
        }

        Notification.NotificationBuilder builder = Notification.builder()
                .type(type)
                .titre(b.titre().trim())
                .message(b.message())
                .categorie(b.categorie())
                .lien(b.lien())
                .ressourceType(b.ressourceType())
                .ressourceId(b.ressourceId());

        if (b.idDestinataire() != null) {
            builder.idDestinataire(b.idDestinataire());
        } else {
            // Phase 4 : sans destinataire, l'audience est OBLIGATOIRE et explicite.
            // Plus aucun défaut TOUS — un oubli de champ ne doit jamais devenir
            // une diffusion à tout le monde.
            if (b.audience() == null || b.audience().isBlank()) {
                throw new IllegalArgumentException(
                        "audience obligatoire en l'absence de destinataire (ADMIN ou TOUS)");
            }
            Notification.Audience audience;
            try {
                audience = Notification.Audience.valueOf(b.audience());
            } catch (Exception e) {
                throw new IllegalArgumentException("audience inconnue : " + b.audience());
            }
            builder.audience(audience);
        }
        return creer(builder.build());
    }

    @Transactional(readOnly = true)
    public Page<NotificationDto> inbox(Long idActeur, Pageable pageable) {
        // Audience ADMIN : staff uniquement — un client ne doit jamais la voir.
        return repo.inbox(idActeur, Roles.isStaff(), pageable).map(NotificationDto::from);
    }

    @Transactional(readOnly = true)
    public long countNonLues(Long idActeur) {
        return repo.countNonLues(idActeur, Roles.isStaff());
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> parType(Long idActeur, Notification.Type type, Pageable pageable) {
        return repo.inbox(idActeur, Roles.isStaff(), pageable).stream()
                .filter(n -> n.getType() == type)
                .map(NotificationDto::from)
                .toList();
    }

    /**
     * Marque une notification comme lue — réservé au destinataire (ou audience
     * visible : TOUS pour tous, ADMIN pour le staff). Toute autre tentative est
     * refusée (403) : évite qu'un acteur modifie les notifications d'un autre.
     */
    @Transactional
    public void marquerLue(Long idNotification, Long idActeur) {
        Notification n = repo.findById(idNotification).orElse(null);
        if (n == null) return;   // inexistante : rien à faire, sans révéler son existence

        boolean destinataire = idActeur != null
                && (idActeur.equals(n.getIdDestinataire())
                    || idActeur.equals(n.getIdActeurDestinataireUnique()));
        boolean audienceVisible = n.getAudience() == Notification.Audience.TOUS
                || (n.getAudience() == Notification.Audience.ADMIN && Roles.isStaff());
        if (!destinataire && !audienceVisible) {
            throw new AccessDeniedException("Notification non destinée à cet acteur");
        }

        if (!Boolean.TRUE.equals(n.getLue())) {
            n.setLue(true);
            n.setLueLe(LocalDateTime.now());
            repo.save(n);
        }
    }

    @Transactional
    public void marquerToutesLues(Long idActeur) {
        repo.inbox(idActeur, Roles.isStaff(), Pageable.ofSize(1000)).getContent().forEach(dto -> {
            repo.findById(dto.getIdNotification()).ifPresent(n -> {
                if (!Boolean.TRUE.equals(n.getLue())) {
                    n.setLue(true);
                    n.setLueLe(LocalDateTime.now());
                    repo.save(n);
                }
            });
        });
    }

    /** Supprime les notifications lues de plus de 30 jours (nettoyage périodique). */
    @Transactional
    public int purgerLuesAnciennes(int jours) {
        return repo.purgerLuesAvant(LocalDateTime.now().minusDays(jours));
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    private static String titre(Media m) {
        return m.getTitre() != null ? m.getTitre() : "sans titre";
    }

    private static String tronq(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String tailleLisible(Long octets) {
        if (octets == null) return "—";
        if (octets < 1024) return octets + " o";
        if (octets < 1024 * 1024) return (octets / 1024) + " Ko";
        return String.format("%.1f Mo", octets / 1024.0 / 1024.0);
    }
}