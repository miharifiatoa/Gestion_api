package org.solohotseApi.service;

import org.solohotseApi.entity.ValeurAttribut;
import java.util.List;

public interface ValeurAttributService {
    ValeurAttribut create(ValeurAttribut entity);
    ValeurAttribut getById(Long id);
    List<ValeurAttribut> getAll();
    ValeurAttribut update(Long id, ValeurAttribut entity);
    void delete(Long id);
}
