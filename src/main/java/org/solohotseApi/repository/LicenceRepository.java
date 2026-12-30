package org.solohotseApi.repository;

import org.solohotseApi.entity.Licence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LicenceRepository extends JpaRepository<Licence, String> {
    List<Licence> findByActifTrue();
}