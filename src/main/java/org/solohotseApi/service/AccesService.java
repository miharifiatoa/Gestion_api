package org.solohotseApi.service;

import org.solohotseApi.dto.*;
import org.solohotseApi.entity.ActeurAcces;

import java.util.List;

public interface AccesService {

    /** Helpers de garde. */
    boolean canAccessProgramme(Long idActeur, Long idProgramme);
    boolean canAccessActivite(Long idActeur, Long idActivite);
    boolean canAccessGroupement(Long idActeur, Long idGroupement);
    boolean canAccessLocalisation(Long idActeur, Long idLocalisation);
    boolean canAccessBeneficiaire(Long idActeur, Long idBeneficiaire);

    /* ── Périmètre ── */
    PerimetreDto resolveEffectif(Long idActeur);
    List<AccesEntryDto> listActeurAcces(Long idActeur);
    List<AccesEntryDto> listRoleAcces(Long idActeur);
    void replaceActeurAcces(Long idActeur, List<AccesWriteRequest> entries, Long accordePar);
    AccesEntryDto addActeurAcces(Long idActeur, AccesWriteRequest req, Long accordePar);
    void removeActeurAcces(Long idActeur, ActeurAcces.TypeAcces type, Long idCible);

    /** Vrai si l'acteur `me` est global (rôle global). */
    boolean isGlobal(Long idActeur);

    /**
     * Vrai si `me` et `other` partagent au moins un périmètre
     * (programme, localisation, groupement ou activité).
     * Utilisé pour filtrer la liste des acteurs visibles.
     */
    boolean samePerimetre(Long me, Long other);
}