package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.ValeurAttribut;
import org.solohotseApi.repository.ValeurAttributRepository;
import org.solohotseApi.service.ValeurAttributService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ValeurAttributServiceImpl implements ValeurAttributService {

    private final ValeurAttributRepository repository;

    @Override
    public ValeurAttribut create(ValeurAttribut entity) {
        return repository.save(entity);
    }

    @Override
    public ValeurAttribut getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("ValeurAttribut introuvable avec l'id : " + id));
    }

    @Override
    public List<ValeurAttribut> getAll() {
        return repository.findAll();
    }

    @Override
    public ValeurAttribut update(Long id, ValeurAttribut entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
