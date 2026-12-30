package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.NiveauLocalisation;
import org.solohotseApi.repository.NiveauLocalisationRepository;
import org.solohotseApi.service.NiveauLocalisationService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NiveauLocalisationServiceImpl implements NiveauLocalisationService {

    private final NiveauLocalisationRepository repository;

    @Override
    public NiveauLocalisation create(NiveauLocalisation entity) {
        return repository.save(entity);
    }

    @Override
    public NiveauLocalisation getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("NiveauLocalisation introuvable avec l'id : " + id));
    }

    @Override
    public List<NiveauLocalisation> getAll() {
        return repository.findAll();
    }

    @Override
    public NiveauLocalisation update(Long id, NiveauLocalisation entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
