package org.solohotseApi.service;

import org.solohotseApi.entity.NiveauLocalisation;
import java.util.List;

public interface NiveauLocalisationService {
    NiveauLocalisation create(NiveauLocalisation entity);
    NiveauLocalisation getById(Long id);
    List<NiveauLocalisation> getAll();
    NiveauLocalisation update(Long id, NiveauLocalisation entity);
    void delete(Long id);
}
