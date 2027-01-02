package org.solohotseApi.service;

import org.solohotseApi.dto.ActeurDto;
import org.solohotseApi.entity.Acteur;

import java.util.List;

public interface ActeurService {

    /* ── Usage interne ── */
    Acteur create(Acteur entity);
    Acteur getById(Long id);
    List<Acteur> getAll();
    Acteur update(Long id, Acteur entity);
    void delete(Long id);
    List<Acteur> listerActeurParSonRole(Long idRole);

    /* ── API HTTP (DTO) ── */
    ActeurDto createDto(Acteur entity);
    ActeurDto updateDto(Long id, Acteur entity);

    /** F-09 : active/désactive un acteur sans toucher au reste du profil. */
    ActeurDto definirActif(Long id, boolean actif);

    /** Filtre par périmètre de l'acteur courant (null = pas de filtre, réservé admin). */
    List<ActeurDto> getAllWithScopes(Long me);

    ActeurDto getByIdWithScopes(Long id);

    /** Filtre par périmètre de l'acteur courant. */
    List<ActeurDto> listerParRoleDto(Long idRole, Long me);

    /** Délègue à AccesService.isGlobal — exposé pour le contrôleur. */
    boolean isGlobal(Long idActeur);
}