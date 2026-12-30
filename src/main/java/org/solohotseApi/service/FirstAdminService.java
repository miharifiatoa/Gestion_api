package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.entity.RoleActeur.Permission;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.PersonneRepository;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.security.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FirstAdminService {

    private final org.solohotseApi.i18n.Messages messages;

    private static final String ADMIN_CODE = "ADMIN_SYS";
    private static final String ADMIN_DESIGNATION = "admin-sys";

    private final ActeurRepository acteurRepository;
    private final RoleActeurRepository roleRepository;
    private final PersonneRepository personneRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtProvider;

    /** Initialisé dès qu'un acteur existe (les rôles seedés ne comptent pas). */
    @Transactional(readOnly = true)
    public boolean isInitialized() {
        return acteurRepository.count() > 0;
    }

    @Transactional
    public Map<String, Object> initFirstAdmin() {
        if (isInitialized()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    messages.t("erreur.admin.deja.initialise"));
        }

        // 1. Rôle admin-sys : réutilise un rôle existant (seed) ou le crée
        RoleActeur roleAdmin = roleRepository.findByCodeIgnoreCase(ADMIN_CODE)
                .orElseGet(() -> roleRepository.save(RoleActeur.builder()
                        .code(ADMIN_CODE)
                        .designationRole(ADMIN_DESIGNATION)
                        .description("Administrateur système")
                        .isSystem(true)
                        .niveauHierarchique(0)
                        .accesGlobal(true)
                        .includeChildren(true)
                        .permissions(new HashSet<>(Set.of(Permission.ALL)))
                        .build()));

        // 2. Personne liée
        Personne personne = personneRepository.save(Personne.builder()
                .nomComplet("Administrateur Système Solohotse")
                .cin("000000000000")
                .email("admin-sys@solohotse.com")
                .telephone("0320000000")
                .build());

        // 3. Acteur admin/admin
        Acteur acteur = acteurRepository.save(Acteur.builder()
                .nomUtilisateur("admin")
                .motDePasse(passwordEncoder.encode("admin"))
                .actif(true)
                .role(roleAdmin)
                .personne(personne)
                .build());

        // 4. Token JWT
        String token = jwtProvider.generateToken(
                acteur.getIdActeur(),
                acteur.getNomUtilisateur(),
                roleAdmin.getDesignationRole());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", "Premier admin-sys créé avec succès");
        out.put("nomUtilisateur", acteur.getNomUtilisateur());
        out.put("role", roleAdmin.getDesignationRole());
        out.put("roleCode", roleAdmin.getCode());
        out.put("idActeur", acteur.getIdActeur());
        out.put("idPersonne", personne.getIdPersonne());
        out.put("isFirstLogin", true);
        out.put("token", token);
        return out;
    }
}