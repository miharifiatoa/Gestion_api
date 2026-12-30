package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Beneficiaire;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.service.BeneficiaireService;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BeneficiaireServiceImpl implements BeneficiaireService {

    private final BeneficiaireRepository repository;

    @Override
    public Beneficiaire create(Beneficiaire entity) {
        return repository.save(entity);
    }

    @Override
    public Beneficiaire getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Beneficiaire introuvable avec l'id : " + id));
    }

    @Override
    public List<Beneficiaire> getAll() {
        return repository.findAll();
    }

    @Override
    public Beneficiaire update(Long id, Beneficiaire entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
