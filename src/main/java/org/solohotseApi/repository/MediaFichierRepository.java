package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaFichier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MediaFichierRepository extends JpaRepository<MediaFichier, Long> {

    /** Tous les fichiers d'un média (toutes variantes confondues). */
    List<MediaFichier> findByMedia_IdMedia(Long idMedia);

    /** F-20 : suppression des lignes de fichiers d'un dépôt expiré (dans une transaction). */
    void deleteByMedia_IdMedia(Long idMedia);

    /**
     * Première ligne correspondant à la variante demandée (variante stockée en String).
     */
    Optional<MediaFichier> findByMedia_IdMediaAndVariante(Long idMedia, String variante);

    /**
     * Overload typé : accepte directement l'enum.
     * Utilisé par MediaSerieService / MediaWorker pour récupérer une variante précise.
     */
    default Optional<MediaFichier> findFirstByMedia_IdMediaAndVariante(Long idMedia, MediaFichier.Variante variante) {
        return findByMedia_IdMediaAndVariante(idMedia, variante.name());
    }

    /** Premier fichier (n'importe quelle variante) — fallback. */
    Optional<MediaFichier> findFirstByMedia_IdMedia(Long idMedia);

    /**
     * Toutes les clés MinIO présentes en base.
     * Utilisé par {@code MediaOrphanCleaner} pour détecter les fichiers présents
     * dans MinIO mais absents de la base (orphelins à supprimer).
     */
    @Query("SELECT mf.cleObjet FROM MediaFichier mf")
    List<String> findAllKeys();
}