package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.repository.ActiviteRepository;
import org.solohotseApi.service.ActiviteService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ActiviteServiceImpl implements ActiviteService {

    private final ActiviteRepository repository;

    @Override
    public Activite create(Activite entity) {
        return repository.save(entity);
    }

    @Override
    public Activite getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Activite introuvable avec l'id : " + id));
    }

    @Override
    public List<Activite> getAll() {
        return repository.findAll();
    }

    @Override
    public Activite update(Long id, Activite entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
