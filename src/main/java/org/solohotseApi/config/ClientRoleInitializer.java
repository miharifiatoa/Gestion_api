package org.solohotseApi.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.RoleActeurRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class ClientRoleInitializer implements ApplicationRunner {

    private final RoleActeurRepository roles;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (roles.existsByCodeIgnoreCase("CLIENT")) {
            log.debug("Rôle CLIENT déjà présent, skip.");
            return;
        }

        RoleActeur client = RoleActeur.builder()
                .code("CLIENT")
                .designationRole("Client")
                .description("Acheteur de la vitrine (connexion par code email)")
                .isSystem(true)                 // ⬅️ rôle système : non modifiable
                .niveauHierarchique(200)        // ⬅️ le plus bas (100 = terrain, 0 = super admin)
                .accesGlobal(false)             // ⬅️ jamais global
                .includeChildren(false)
                .build();

        // Permissions minimales
        client.getPermissions().add(RoleActeur.Permission.MEDIA_READ);
        client.getPermissions().add(RoleActeur.Permission.TARIF_READ);
        client.getPermissions().add(RoleActeur.Permission.LICENCE_READ);
        client.getPermissions().add(RoleActeur.Permission.COMMANDE_READ);
        client.getPermissions().add(RoleActeur.Permission.NOTIFICATION_READ);

        roles.save(client);
        log.info("Rôle CLIENT créé (niveau=200, isSystem=true, 5 permissions).");
    }
}