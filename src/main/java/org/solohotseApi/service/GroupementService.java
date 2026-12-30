package org.solohotseApi.service;

import org.solohotseApi.entity.Groupement;
import java.util.List;

public interface GroupementService {
    Groupement create(Groupement entity);
    Groupement getById(Long id);
    List<Groupement> getAll();
    Groupement update(Long id, Groupement entity);
    void delete(Long id);
}
