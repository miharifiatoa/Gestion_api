package org.solohotseApi.service;

import org.solohotseApi.entity.Personne;
import java.util.List;

public interface PersonneService {
    Personne create(Personne entity);
    Personne getById(Long id);
    List<Personne> getAll();
    Personne update(Long id, Personne entity);
    void delete(Long id);
}
