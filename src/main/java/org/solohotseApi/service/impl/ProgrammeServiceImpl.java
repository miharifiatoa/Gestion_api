package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Programme;
import org.solohotseApi.repository.ProgrammeRepository;
import org.solohotseApi.service.ProgrammeService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProgrammeServiceImpl implements ProgrammeService {

    private final ProgrammeRepository repository;

    @Override
    public Programme create(Programme entity) {
        return repository.save(entity);
    }

    @Override
    public Programme getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Programme introuvable avec l'id : " + id));
    }

    @Override
    public List<Programme> getAll() {
        return repository.findAll();
    }

    @Override
    public Programme update(Long id, Programme entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
