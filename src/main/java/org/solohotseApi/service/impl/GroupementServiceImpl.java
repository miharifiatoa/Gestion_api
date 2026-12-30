package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.repository.GroupementRepository;
import org.solohotseApi.service.GroupementService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GroupementServiceImpl implements GroupementService {

    private final GroupementRepository repository;

    @Override
    public Groupement create(Groupement entity) {
        return repository.save(entity);
    }

    @Override
    public Groupement getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Groupement introuvable avec l'id : " + id));
    }

    @Override
    public List<Groupement> getAll() {
        return repository.findAll();
    }

    @Override
    public Groupement update(Long id, Groupement entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
