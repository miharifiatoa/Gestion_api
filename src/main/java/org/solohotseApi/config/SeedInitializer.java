package org.solohotseApi.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Seeds applicatifs pour les bases FRAÎCHES : les migrations Flyway gardées
 * (V20250101_*) s'exécutent AVANT la création du schéma par Hibernate — sur un
 * nouvel environnement, elles n'ont donc rien trouvé. Ce seeder s'exécute
 * APRÈS Hibernate (ApplicationRunner) et applique les mêmes données de
 * façon IDEMPOTENTE (WHERE NOT EXISTS) : sans effet sur une base existante,
 * complet sur une base neuve.
 *
 * <p>Aucun secret ni donnée personnelle : nomenclatures et rôles projet.</p>
 */
@Slf4j
@Component
@Order(20)   // après ClientRoleInitializer (10)
@RequiredArgsConstructor
public class SeedInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    private record Taxon(String axe, String code, String libelle, int ordre) {}

    private static final List<Taxon> TAXONS = List.of(
            new Taxon("CATEGORIE", "AGRONOMIE", "Agronomie", 10),
            new Taxon("CATEGORIE", "SOCIO_CULT", "Socio-culturel", 20),
            new Taxon("CATEGORIE", "BIODIVERSITE", "Biodiversité du Sud", 30),
            new Taxon("CATEGORIE", "AUTRE", "Autre", 99),
            new Taxon("NATURE", "PAYSAGE", "Paysage", 10),
            new Taxon("NATURE", "PORTRAIT", "Portrait", 20),
            new Taxon("NATURE", "FAUNE", "Faune", 30),
            new Taxon("NATURE", "FLORE", "Flore", 40),
            new Taxon("NATURE", "SCENE_VIE", "Scène de vie", 50),
            new Taxon("NATURE", "OBJET", "Objet / artefact", 60),
            new Taxon("NATURE", "DOCUMENT", "Document", 70)
    );

    private record RoleProjet(String code, String designation, String description,
                              int niveau, List<String> permissions) {}

    private static final List<RoleProjet> ROLES_PROJET = List.of(
            new RoleProjet("CHEF_MISSION", "Chef de mission",
                    "Pilote plusieurs programmes", 20,
                    List.of("PROGRAMME_READ", "ACTIVITE_READ", "BENEFICIAIRE_READ",
                            "ANALYTICS_READ", "EXPORT_CSV", "ACTEUR_READ")),
            new RoleProjet("COORDINATEUR_PROJET", "Coordinateur de projet",
                    "Pilote un programme et ses localisations", 30,
                    List.of("PROGRAMME_READ", "ACTIVITE_READ", "ACTIVITE_WRITE",
                            "BENEFICIAIRE_READ", "BENEFICIAIRE_WRITE", "GROUPEMENT_READ",
                            "VALEUR_READ", "VALEUR_WRITE", "IMPORT_EXCEL", "EXPORT_CSV")),
            new RoleProjet("RESPONSABLE_TECHNIQUE", "Responsable technique",
                    "Gère activités et attributs", 40,
                    List.of("ACTIVITE_READ", "ACTIVITE_WRITE", "ATTRIBUT_READ",
                            "ATTRIBUT_WRITE", "VALEUR_READ", "VALEUR_WRITE", "IMPORT_EXCEL")),
            new RoleProjet("AGENT_TERRAIN", "Agent terrain",
                    "Saisie bénéficiaires et valeurs", 80,
                    List.of("BENEFICIAIRE_READ", "BENEFICIAIRE_WRITE", "VALEUR_READ",
                            "VALEUR_WRITE", "LOCALISATION_READ")),
            new RoleProjet("RESPONSABLE_FINANCIER", "Responsable financier",
                    "Lecture programmes + gestion paiements", 30,
                    List.of("PROGRAMME_READ", "TARIF_READ", "COMMANDE_READ",
                            "COMMANDE_WRITE", "PAIEMENT_WRITE", "LICENCE_READ",
                            "AUDIT_READ", "EXPORT_CSV")),
            new RoleProjet("SUPERVISEUR_SE", "Superviseur suivi-éval.",
                    "Lecture complète, analytics", 40,
                    List.of("PROGRAMME_READ", "ACTIVITE_READ", "BENEFICIAIRE_READ",
                            "GROUPEMENT_READ", "LOCALISATION_READ", "VALEUR_READ",
                            "ANALYTICS_READ", "EXPORT_CSV"))
    );

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (tableAbsente("media_taxon") || tableAbsente("role_acteur")) {
            log.warn("SeedInitializer : tables absentes (schéma non encore créé), seeds ignorés.");
            return;
        }
        int taxons = seederTaxons();
        int roles = seederRolesProjet();
        if (taxons > 0 || roles > 0) {
            log.info("Seeds base fraîche : {} taxon(s) et {} rôle(s) projet ajoutés.", taxons, roles);
        }
    }

    private boolean tableAbsente(String table) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
        return n == null || n == 0;
    }

    private int seederTaxons() {
        int ajout = 0;
        for (Taxon t : TAXONS) {
            ajout += jdbc.update("""
                    INSERT INTO media_taxon (axe, code, libelle, ordre, actif)
                    SELECT ?, ?, ?, ?, TRUE
                    WHERE NOT EXISTS (SELECT 1 FROM media_taxon WHERE axe = ? AND code = ?)
                    """, t.axe(), t.code(), t.libelle(), t.ordre(), t.axe(), t.code());
        }
        return ajout;
    }

    private int seederRolesProjet() {
        int ajout = 0;
        for (RoleProjet r : ROLES_PROJET) {
            boolean roleExistant = Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM role_acteur WHERE code = ?)",
                    Boolean.class, r.code()));
            if (!roleExistant) {
                jdbc.update("""
                        INSERT INTO role_acteur (code, designation_role, description,
                                                 is_system, niveau_hierarchique,
                                                 acces_global, include_children)
                        VALUES (?, ?, ?, FALSE, ?, FALSE, TRUE)
                        """, r.code(), r.designation(), r.description(), r.niveau());
                ajout++;
            }
            Long idRole = jdbc.queryForObject(
                    "SELECT id_role_acteur FROM role_acteur WHERE code = ?", Long.class, r.code());
            for (String permission : r.permissions()) {
                jdbc.update("""
                        INSERT INTO role_permissions (id_role_acteur, permission)
                        SELECT ?, ?
                        WHERE NOT EXISTS (SELECT 1 FROM role_permissions
                                          WHERE id_role_acteur = ? AND permission = ?)
                        """, idRole, permission, idRole, permission);
            }
        }
        return ajout;
    }
}
