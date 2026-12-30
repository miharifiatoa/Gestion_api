package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.repository.PersonneRepository;
import org.solohotseApi.service.PersonneService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PersonneServiceImpl implements PersonneService {

    private final PersonneRepository repository;

    @Override
    public Personne create(Personne entity) {
        return repository.save(entity);
    }

    @Override
    public Personne getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Personne introuvable avec l'id : " + id));
    }

    @Override
    public List<Personne> getAll() {
        return repository.findAll();
    }

    @Override
    public Personne update(Long id, Personne entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
