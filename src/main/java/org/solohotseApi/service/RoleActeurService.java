package org.solohotseApi.service;

import org.solohotseApi.dto.ActeurDto.RoleDto;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface RoleActeurService {
    RoleDto create(RoleDto in);
    RoleDto getById(Long id);
    RoleDto getByCode(String code);
    List<RoleDto> getAll();
    RoleDto update(Long id, RoleDto in);
    void delete(Long id);
    RoleDto setPermissions(Long id, Set<String> permissions);
    RoleDto setAcces(Long id, Map<String, Object> body);
}