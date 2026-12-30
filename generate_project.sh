#!/bin/bash

# ============================================================
#  Script de génération de la structure Spring Boot
#  Projet : solohotseApi
#  Basé sur le diagramme de classes fourni
# ============================================================

BASE="src/main/java/org/solohotseApi"
PACKAGES=("entity" "repository" "service" "service/impl" "controller" "dto" "mapper" "exception")

echo "📁 Création de l'arborescence des packages..."
for pkg in "${PACKAGES[@]}"; do
    mkdir -p "$BASE/$pkg"
done
echo "✅ Packages créés."

# ============================================================
# ENTITIES
# ============================================================
echo "📝 Génération des entités..."

# --- RoleActeur ---
cat > "$BASE/entity/RoleActeur.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "role_acteur")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleActeur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idRoleActeur;

    @Column(nullable = false, unique = true)
    private String designationRole;

    @OneToMany(mappedBy = "role", fetch = FetchType.LAZY)
    private List<Acteur> acteurs;
}
EOF

# --- Personne ---
cat > "$BASE/entity/Personne.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "personne")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Personne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPersonne;

    @Column(nullable = false)
    private String nomComplet;

    @Column(unique = true)
    private String cin;
}
EOF

# --- Acteur ---
cat > "$BASE/entity/Acteur.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "acteur")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Acteur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idActeur;

    @Column(nullable = false, unique = true)
    private String nomUtilisateur;

    @Column(nullable = false)
    private String motDePasse;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_role_acteur")
    private RoleActeur role;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "id_personne")
    private Personne personne;
}
EOF

# --- NiveauLocalisation ---
cat > "$BASE/entity/NiveauLocalisation.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "niveau_localisation")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NiveauLocalisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idNiveau;

    @Column(nullable = false)
    private String nomNiveau;

    @OneToMany(mappedBy = "niveau", fetch = FetchType.LAZY)
    private List<Localisation> localisations;
}
EOF

# --- Localisation ---
cat > "$BASE/entity/Localisation.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "localisation")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Localisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLocalisation;

    @Column(nullable = false)
    private String nomLocalisation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_niveau")
    private NiveauLocalisation niveau;

    @OneToMany(mappedBy = "localisation", fetch = FetchType.LAZY)
    private List<Groupement> groupements;
}
EOF

# --- Groupement ---
cat > "$BASE/entity/Groupement.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "groupement")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Groupement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idGroupement;

    @Column(nullable = false)
    private String nomGroupement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_localisation")
    private Localisation localisation;

    @OneToMany(mappedBy = "groupement", fetch = FetchType.LAZY)
    private List<Beneficiaire> beneficiaires;
}
EOF

# --- Beneficiaire ---
cat > "$BASE/entity/Beneficiaire.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "beneficiaire")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Beneficiaire {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idBeneficiaire;

    @Column(nullable = false, unique = true)
    private String codeIdentificationBeneficiaire;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_groupement")
    private Groupement groupement;
}
EOF

# --- Programme ---
cat > "$BASE/entity/Programme.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

@Entity
@Table(name = "programme")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Programme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idProgramme;

    @Column(nullable = false)
    private String nomProgramme;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String collaborateur;

    @Temporal(TemporalType.DATE)
    private Date dateDebut;

    private Timestamp duree;

    @OneToMany(mappedBy = "programme", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Activite> activites;
}
EOF

# --- Activite ---
cat > "$BASE/entity/Activite.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "activite")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Activite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idActivite;

    @Column(nullable = false)
    private String nomActivite;

    private String typeActivite;

    private String objectifActivite;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_programme")
    private Programme programme;

    @OneToMany(mappedBy = "activite", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<AttributDefinition> attributDefinitions;
}
EOF

# --- AttributDefinition ---
cat > "$BASE/entity/AttributDefinition.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "attribut_definition")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttributDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAttribut;

    @Column(nullable = false)
    private String nomAttribut;

    private String typeDonnee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_activite")
    private Activite activite;

    @OneToMany(mappedBy = "attribut", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<ValeurAttribut> valeurs;
}
EOF

# --- ValeurAttribut ---
cat > "$BASE/entity/ValeurAttribut.java" << 'EOF'
package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "valeur_attribut")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ValeurAttribut {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idValeur;

    private String contenu;

    private String idRecGroupe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_attribut")
    private AttributDefinition attribut;
}
EOF

echo "✅ Entités générées."

# ============================================================
# REPOSITORIES
# ============================================================
echo "📝 Génération des repositories..."

for ENTITY in RoleActeur Personne Acteur NiveauLocalisation Localisation Groupement Beneficiaire Programme Activite AttributDefinition ValeurAttribut; do
cat > "$BASE/repository/${ENTITY}Repository.java" << EOF
package org.solohotseApi.repository;

import org.solohotseApi.entity.${ENTITY};
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ${ENTITY}Repository extends JpaRepository<${ENTITY}, Long> {
}
EOF
done

# Méthodes spécifiques utiles
cat >> "$BASE/repository/ActeurRepository.java" << 'EOF'

// Méthodes supplémentaires — ajoutez après l'accolade fermante de l'interface
EOF

# Réécriture complète avec méthodes custom
cat > "$BASE/repository/ActeurRepository.java" << 'EOF'
package org.solohotseApi.repository;

import org.solohotseApi.entity.Acteur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface ActeurRepository extends JpaRepository<Acteur, Long> {
    Optional<Acteur> findByNomUtilisateur(String nomUtilisateur);
    boolean existsByNomUtilisateur(String nomUtilisateur);
}
EOF

cat > "$BASE/repository/BeneficiaireRepository.java" << 'EOF'
package org.solohotseApi.repository;

import org.solohotseApi.entity.Beneficiaire;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface BeneficiaireRepository extends JpaRepository<Beneficiaire, Long> {
    Optional<Beneficiaire> findByCodeIdentificationBeneficiaire(String code);
    List<Beneficiaire> findByGroupementIdGroupement(Long idGroupement);
}
EOF

cat > "$BASE/repository/LocalisationRepository.java" << 'EOF'
package org.solohotseApi.repository;

import org.solohotseApi.entity.Localisation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface LocalisationRepository extends JpaRepository<Localisation, Long> {
    List<Localisation> findByNiveauIdNiveau(Long idNiveau);
}
EOF

cat > "$BASE/repository/ActiviteRepository.java" << 'EOF'
package org.solohotseApi.repository;

import org.solohotseApi.entity.Activite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ActiviteRepository extends JpaRepository<Activite, Long> {
    List<Activite> findByProgrammeIdProgramme(Long idProgramme);
    List<Activite> findByTypeActivite(String typeActivite);
}
EOF

echo "✅ Repositories générés."

# ============================================================
# SERVICES (interfaces)
# ============================================================
echo "📝 Génération des services..."

for ENTITY in RoleActeur Personne Acteur NiveauLocalisation Localisation Groupement Beneficiaire Programme Activite AttributDefinition ValeurAttribut; do
cat > "$BASE/service/${ENTITY}Service.java" << EOF
package org.solohotseApi.service;

import org.solohotseApi.entity.${ENTITY};
import java.util.List;

public interface ${ENTITY}Service {
    ${ENTITY} create(${ENTITY} entity);
    ${ENTITY} getById(Long id);
    List<${ENTITY}> getAll();
    ${ENTITY} update(Long id, ${ENTITY} entity);
    void delete(Long id);
}
EOF
done

# Service Acteur avec login
cat > "$BASE/service/ActeurService.java" << 'EOF'
package org.solohotseApi.service;

import org.solohotseApi.entity.Acteur;
import java.util.List;

public interface ActeurService {
    Acteur create(Acteur entity);
    Acteur getById(Long id);
    List<Acteur> getAll();
    Acteur update(Long id, Acteur entity);
    void delete(Long id);
    Acteur login(String nomUtilisateur, String motDePasse);
    List<Acteur> listerActeurParSonRole(Long idRole);
}
EOF

echo "✅ Interfaces de service générées."

# ============================================================
# SERVICE IMPLEMENTATIONS
# ============================================================
echo "📝 Génération des implémentations de service..."

for ENTITY in RoleActeur Personne NiveauLocalisation Localisation Groupement Beneficiaire Programme Activite AttributDefinition ValeurAttribut; do
REPO="${ENTITY}Repository"
cat > "$BASE/service/impl/${ENTITY}ServiceImpl.java" << EOF
package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.${ENTITY};
import org.solohotseApi.repository.${REPO};
import org.solohotseApi.service.${ENTITY}Service;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ${ENTITY}ServiceImpl implements ${ENTITY}Service {

    private final ${REPO} repository;

    @Override
    public ${ENTITY} create(${ENTITY} entity) {
        return repository.save(entity);
    }

    @Override
    public ${ENTITY} getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("${ENTITY} introuvable avec l'id : " + id));
    }

    @Override
    public List<${ENTITY}> getAll() {
        return repository.findAll();
    }

    @Override
    public ${ENTITY} update(Long id, ${ENTITY} entity) {
        getById(id); // vérifie l'existence
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }
}
EOF
done

# ActeurServiceImpl avec login
cat > "$BASE/service/impl/ActeurServiceImpl.java" << 'EOF'
package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.service.ActeurService;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ActeurServiceImpl implements ActeurService {

    private final ActeurRepository repository;

    @Override
    public Acteur create(Acteur entity) {
        return repository.save(entity);
    }

    @Override
    public Acteur getById(Long id) {
        return repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Acteur introuvable avec l'id : " + id));
    }

    @Override
    public List<Acteur> getAll() {
        return repository.findAll();
    }

    @Override
    public Acteur update(Long id, Acteur entity) {
        getById(id);
        return repository.save(entity);
    }

    @Override
    public void delete(Long id) {
        getById(id);
        repository.deleteById(id);
    }

    @Override
    public Acteur login(String nomUtilisateur, String motDePasse) {
        return repository.findByNomUtilisateur(nomUtilisateur)
            .filter(a -> a.getmotDePasse().equals(motDePasse))
            .orElseThrow(() -> new RuntimeException("Identifiants incorrects"));
    }

    @Override
    public List<Acteur> listerActeurParSonRole(Long idRole) {
        return repository.findAll().stream()
            .filter(a -> a.getRole() != null && a.getRole().getIdRoleActeur().equals(idRole))
            .collect(Collectors.toList());
    }
}
EOF

echo "✅ Implémentations générées."

# ============================================================
# CONTROLLERS
# ============================================================
echo "📝 Génération des controllers..."

for ENTITY in RoleActeur Personne NiveauLocalisation Localisation Groupement Beneficiaire Programme Activite AttributDefinition ValeurAttribut; do
LOWER=$(echo "$ENTITY" | sed 's/\([A-Z]\)/-\1/g' | sed 's/^-//' | tr '[:upper:]' '[:lower:]')
cat > "$BASE/controller/${ENTITY}Controller.java" << EOF
package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.${ENTITY};
import org.solohotseApi.service.${ENTITY}Service;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/${LOWER}s")
@RequiredArgsConstructor
@Tag(name = "${ENTITY}", description = "Gestion des ${ENTITY}")
public class ${ENTITY}Controller {

    private final ${ENTITY}Service service;

    @GetMapping
    @Operation(summary = "Lister tous les ${ENTITY}")
    public ResponseEntity<List<${ENTITY}>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un ${ENTITY} par ID")
    public ResponseEntity<${ENTITY}> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    @Operation(summary = "Créer un ${ENTITY}")
    public ResponseEntity<${ENTITY}> create(@RequestBody ${ENTITY} entity) {
        return ResponseEntity.ok(service.create(entity));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un ${ENTITY}")
    public ResponseEntity<${ENTITY}> update(@PathVariable Long id, @RequestBody ${ENTITY} entity) {
        return ResponseEntity.ok(service.update(id, entity));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un ${ENTITY}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
EOF
done

# ActeurController avec login
cat > "$BASE/controller/ActeurController.java" << 'EOF'
package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.service.ActeurService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/acteurs")
@RequiredArgsConstructor
@Tag(name = "Acteur", description = "Gestion des acteurs et authentification")
public class ActeurController {

    private final ActeurService service;

    @GetMapping
    @Operation(summary = "Lister tous les acteurs")
    public ResponseEntity<List<Acteur>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un acteur par ID")
    public ResponseEntity<Acteur> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    @Operation(summary = "Créer un acteur")
    public ResponseEntity<Acteur> create(@RequestBody Acteur entity) {
        return ResponseEntity.ok(service.create(entity));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un acteur")
    public ResponseEntity<Acteur> update(@PathVariable Long id, @RequestBody Acteur entity) {
        return ResponseEntity.ok(service.update(id, entity));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un acteur")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    @Operation(summary = "Authentification d'un acteur")
    public ResponseEntity<Acteur> login(@RequestBody Map<String, String> credentials) {
        return ResponseEntity.ok(
            service.login(credentials.get("nomUtilisateur"), credentials.get("motDePasse"))
        );
    }

    @GetMapping("/par-role/{idRole}")
    @Operation(summary = "Lister les acteurs par rôle")
    public ResponseEntity<List<Acteur>> parRole(@PathVariable Long idRole) {
        return ResponseEntity.ok(service.listerActeurParSonRole(idRole));
    }
}
EOF

echo "✅ Controllers générés."

# ============================================================
# EXCEPTION HANDLER
# ============================================================
echo "📝 Génération du gestionnaire d'exceptions..."

cat > "$BASE/exception/GlobalExceptionHandler.java" << 'EOF'
package org.solohotseApi.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.time.LocalDateTime;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 404,
            "message", ex.getMessage()
        ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 500,
            "message", "Erreur interne : " + ex.getMessage()
        ));
    }
}
EOF

echo "✅ Exception handler généré."

# ============================================================
# APPLICATION PROPERTIES
# ============================================================
echo "📝 Génération de application.properties..."

mkdir -p src/main/resources
cat > src/main/resources/application.properties << 'EOF'
# ==============================
# PostgreSQL
# ==============================
spring.datasource.url=jdbc:postgresql://localhost:5432/solohotse_db
spring.datasource.username=postgres
spring.datasource.password=votre_mot_de_passe
spring.datasource.driver-class-name=org.postgresql.Driver

# ==============================
# Hibernate / JPA
# ==============================
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.properties.hibernate.format_sql=true

# ==============================
# Swagger / OpenAPI
# ==============================
springdoc.api-docs.path=/api-docs
springdoc.swagger-ui.path=/swagger-ui.html
springdoc.swagger-ui.enabled=true

# ==============================
# Serveur
# ==============================
server.port=8080
EOF

echo "✅ application.properties généré."

# ============================================================
# RÉSUMÉ
# ============================================================
echo ""
echo "=============================================="
echo "  ✅ GÉNÉRATION TERMINÉE AVEC SUCCÈS"
echo "=============================================="
echo ""
echo "📦 Structure créée :"
echo "   entity/          → 11 entités JPA"
echo "   repository/      → 11 repositories JPA"
echo "   service/         → 11 interfaces de service"
echo "   service/impl/    → 11 implémentations"
echo "   controller/      → 11 controllers REST"
echo "   exception/       → GlobalExceptionHandler"
echo ""
echo "🚀 Prochaines étapes :"
echo "   1. Modifier application.properties avec vos credentials PostgreSQL"
echo "   2. Créer la base de données : CREATE DATABASE solohotse_db;"
echo "   3. Lancer : mvn spring-boot:run"
echo "   4. Swagger UI : http://localhost:8080/swagger-ui.html"
echo "=============================================="
