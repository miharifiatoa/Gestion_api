package org.solohotseApi.service;

import org.solohotseApi.entity.Beneficiaire;
import java.util.List;

public interface BeneficiaireService {
    Beneficiaire create(Beneficiaire entity);
    Beneficiaire getById(Long id);
    List<Beneficiaire> getAll();
    Beneficiaire update(Long id, Beneficiaire entity);
    void delete(Long id);
}
