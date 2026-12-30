package org.solohotseApi.service;

import org.solohotseApi.entity.Programme;
import java.util.List;

public interface ProgrammeService {
    Programme create(Programme entity);
    Programme getById(Long id);
    List<Programme> getAll();
    Programme update(Long id, Programme entity);
    void delete(Long id);
}
