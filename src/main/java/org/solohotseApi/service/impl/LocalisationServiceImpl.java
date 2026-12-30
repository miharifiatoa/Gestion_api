package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Localisation;
import org.solohotseApi.repository.LocalisationRepository;
import org.solohotseApi.service.LocalisationService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LocalisationServiceImpl implements LocalisationService {

    private final LocalisationRepository repository;

    @Override
    public Localisation create(Localisation entity) {
        return repository.save(entity);
    }

    @Override
    public Localisation getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Localisation introuvable avec l'id : " + id));
    }

    @Override
    public List<Localisation> getAll() {
        return repository.findAll();
    }

    @Override
    public Localisation update(Long id, Localisation entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
