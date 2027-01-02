package org.solohotseApi.dto;

import org.solohotseApi.entity.Personne;

/**
 * Vue d'une {@code Personne} avec masquage des identifiants sensibles
 * (F-12) : CIN et téléphone ne sont livrés en clair qu'au staff à portée
 * globale. Le staff à périmètre reçoit des valeurs tronquées côté droit
 * (suffixe conservé pour la reconnaissance), jamais la valeur complète.
 */
public record PersonneDto(Long idPersonne, String nomComplet, String email,
                          String telephone, String cin, Long beneficiaireId,
                          boolean informationsMasquees) {

    public static PersonneDto de(Personne p, boolean masquerPii) {
        if (p == null) return null;
        return new PersonneDto(
                p.getIdPersonne(),
                p.getNomComplet(),
                p.getEmail(),
                masquerPii ? masquer(p.getTelephone()) : p.getTelephone(),
                masquerPii ? masquer(p.getCin()) : p.getCin(),
                p.getBeneficiaire() != null ? p.getBeneficiaire().getIdBeneficiaire() : null,
                masquerPii);
    }

    /** Conserve au plus les 4 derniers caractères, préfixés par des '*'. */
    public static String masquer(String valeur) {
        if (valeur == null || valeur.isBlank()) return null;
        int garder = Math.min(4, valeur.length());
        return "*".repeat(Math.max(4, valeur.length() - garder)) + valeur.substring(valeur.length() - garder);
    }
}
