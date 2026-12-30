package org.solohotseApi.service;

import org.solohotseApi.entity.Activite;
import java.util.List;

public interface ActiviteService {
    Activite create(Activite entity);
    Activite getById(Long id);
    List<Activite> getAll();
    Activite update(Long id, Activite entity);
    void delete(Long id);
}
