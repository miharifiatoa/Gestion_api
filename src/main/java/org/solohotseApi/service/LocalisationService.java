package org.solohotseApi.service;

import org.solohotseApi.entity.Localisation;
import java.util.List;

public interface LocalisationService {
    Localisation create(Localisation entity);
    Localisation getById(Long id);
    List<Localisation> getAll();
    Localisation update(Long id, Localisation entity);
    void delete(Long id);
}
