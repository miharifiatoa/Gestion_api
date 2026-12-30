package org.solohotseApi.dto;

import org.solohotseApi.entity.AttributDefinition;

import java.time.LocalDate;
import java.util.List;

public record AttributDefinitionDto(
        Long idAttribut,
        String nomAttribut,
        String typeTitre,
        LocalDate titreDate,
        String typeDonnee,
        String format,
        String options,
        List<String> optionsListe,
        Double valeurMin,
        Double valeurMax,
        Boolean requis,
        String portee,
        Long idActivite,
        ActiviteRef activitea
) {
    public record ActiviteRef(Long idActivite, String nomActivite) {}

    /** À appeler session ouverte (activite est LAZY). */
    public static AttributDefinitionDto from(AttributDefinition a) {
        if (a == null) return null;
        var act = a.getActivite();
        return new AttributDefinitionDto(
                a.getIdAttribut(), a.getNomAttribut(),
                a.getTypeTitre() == null ? null : a.getTypeTitre().name(), a.getTitreDate(),
                a.getTypeDonnee(), a.getFormat(), a.getOptions(), a.getOptionsListe(),
                a.getValeurMin(), a.getValeurMax(), a.getRequis(),
                a.getPortee() == null ? null : a.getPortee().name(),
                act == null ? null : act.getIdActivite(),
                act == null ? null : new ActiviteRef(act.getIdActivite(), act.getNomActivite()));
    }

    /** Bénéficiaire sans valeur pour un attribut requis, ou valeur invalide. */
    public record Anomalie(Long idBeneficiaire, Long idValeur, String valeur, String message) {}
}