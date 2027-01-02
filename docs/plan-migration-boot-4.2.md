# Plan de migration Spring Boot 3.3.0 → 4.2.x

> **Statut : PLAN — aucune migration exécutée** (instruction du 30/12/2026 :
> « Ne migre pas encore »). Document fondé uniquement sur les sources
> officielles citées + le code réel de ce dépôt. Ce qui n'est pas prouvé par le
> code ou la doc officielle est marqué [À CONFIRMER].

## 1. Pourquoi corriger la recommandation précédente

La reco initiale (analyse externe 02/01/2027) proposait « cible 3.5.x ».
**C'est faux pour l'open source** — confirmé par la page de support officielle
[https://spring.io/projects/spring-boot#support](https://spring.io/projects/spring-boot#support),
consultée le 30/12/2026 :

| Branche | Sortie | Fin support OSS | Fin support Enterprise |
|---|---|---|---|
| **4.2.x** | 2026-11 | **2027-12** | 2028-12 |
| 4.1.x | 2026-06 | 2027-07 | 2028-07 |
| 4.0.x | 2025-11 | 2026-12 | 2027-12 |
| 3.5.x | 2025-05 | **2026-06** | 2032-06 |
| 3.4.x | 2024-11 | 2025-12 | 2026-12 |
| 2.7.x | 2022-05 | 2023-06 | 2029-06 |

- **3.3.x n'apparaît même plus dans le tableau** : OSS terminée 30/06/2025
  (releases finales 3.3.13, 19/06/2025). Depuis, les correctifs de sécurité
  (ex. CVE-2026-40976 CVSS 9.1, avril 2026) ne sont publiés que sur les
  branches supportées — 12 CVEs publiées sans correctif 3.3 [À CONFIRMER :
  applicabilité exacte de chaque CVE à notre usage].
- **3.5.x : OSS terminée le 30/06/2026** (l'utilisateur avait raison) ; elle ne
  survit qu'en support commercial. Une cible « 3.5.x » nous rendrait
  immédiatement hors-support OSS.
- **Branches OSS encore supportées au 30/12/2026 : 4.1.x et 4.2.x.**
  → **Cible : 4.2.x** (fenêtre OSS la plus longue : 2027-12 ; version courante
  4.2.1).

## 2. Compatibilité de CE projet avec 4.2.x

Vérifié dans le code (pas supposé) :

| Élément | État | Verdict |
|---|---|---|
| Java 21 | `pom.xml` `<java.version>21</java.version>` | ✅ Boot 4 exige Java 17+ |
| Spring Boot | `spring-boot-starter-parent` **3.3.0** | ⚠️ à migrer (objet de ce plan) |
| Servlet | Tomcat embarqué (starter-web) | ✅ Boot 4 = Servlet 6.1, Tomcat embarqué géré |
| Flyway | dépendance `flyway-core` simple + `db/migration` | ⚠️ devient `spring-boot-starter-flyway` |
| Jackson | 13 fichiers n'utilisent QUE `com.fasterxml.jackson.annotation` (package conservé en Jackson 3) | ✅ inchangé |
| Jackson databind | **1 fichier** : `src/main/java/integration/PripeoClient.java` | ⚠️ migration `tools.jackson` à faire |
| `spring.jackson.*` dans `application.properties` | aucune propriété | ✅ rien à renommer |
| Spring Session | non utilisé | ✅ N/A |
| Undertow / Batch / Kafka / Mongo / Elasticsearch | non utilisés | ✅ N/A |
| `@MockBean` / `@SpyBean` | **partout dans les tests** (`BaseWebSecurityTest` + ~20 classes slice) | ⚠️⚠️ **REMOVED en 4.0** → `@MockitoBean` |
| `@SpringBootTest` + MockMvc | à vérifier dans les tests d'intégration (LoadSmoke) | [À CONFIRMER] → `@AutoConfigureMockMvc` requis |
| springdoc | `springdoc-openapi-starter-webmvc-ui` **2.6.0** | ⚠️ matrice officielle : Boot 4.2.x → springdoc **3.2.1–3.3.x** ; swagger-core 3.0 / Jackson 3 |
| JJWT 0.12.5 / MinIO 8.5.7 / Tika 3.1.0 / PDFBox 3.0.3 | bibliothèques indépendantes de Spring | ✅ a priori compatibles [À CONFIRMER] |
| `server.forward-headers-strategy=framework` | jar embarqué (pas de war) | ✅ la suppression ne concerne que le war sur conteneur externe |
| Hibernate | géré par Boot (`ddl-auto=validate`) | ⚠️ Boot 4 embarque Hibernate 7 — revalider le schéma contre les migrations Flyway [À CONFIRMER] |
| Spring Security | filter chain custom (`requestMatchers`, `@PreAuthorize`) | ⚠️ Spring Security 7 — API utilisée stable ; relire les release notes Security 7 [À CONFIRMER] |

## 3. Changements cassants 4.0 applicables (guide officiel
[Spring-Boot-4.0-Migration-Guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide))

1. **`@MockBean` / `@SpyBean` SUPPRIMÉS** → `@MockitoBean` / `@MockitoSpyBean`
   (Spring Framework 7). Remplacement direct possible pour nos champs de test ;
   interdits dans les `@Configuration` partagées (nos bases de tests utilisent
   des champs → OK). **C'est le plus gros chantier du projet** (tous les tests
   slice/web).
2. **Modularisation** : nouveaux starters par technologie.
   - `spring-boot-starter-web` → `spring-boot-starter-webmvc` (l'ancien reste
     en alias déprécié) ;
   - `spring-boot-starter-aop` → `spring-boot-starter-aspectj` (AuditReadAspect
     — vérifier si le starter est réellement nécessaire) ;
   - Flyway : dépendance simple → `spring-boot-starter-flyway` ;
   - tests : `spring-boot-starter-test` → starters par techno
     (`spring-boot-starter-security-test` requis pour `@WithMockUser` /
     `@WithUserDetails`), ou passerelle temporaire **`spring-boot-starter-classic`
     + `spring-boot-starter-test-classic`** recommandée par le guide pour un
     upgrade en deux temps.
3. **Jackson 2 → Jackson 3** (`com.fasterxml.jackson` → `tools.jackson` ;
   `jackson-annotations` conserve son package). Mappers auto-configurés
   (`JsonMapper`), `ObjectMapper` bean ne suffit plus. Option de repli
   dépréciée : module `spring-boot-jackson2` + propriétés `spring.jackson2.*`.
   Chez nous : **1 seul fichier concerné** (`PripeoClient`).
4. **Tests** : `@SpringBootTest` ne fournit plus MockMvc/WebClient/
   TestRestTemplate (→ `@AutoConfigureMockMvc`, `@AutoConfigureTestRestTemplate`,
   `@AutoConfigureRestTestClient`) ; `MockitoTestExecutionListener` retiré
   (→ `MockitoExtension` si `@Mock`/`@Captor` tombent en panne) ;
   `spring-security-test` nécessite désormais le starter
   `spring-boot-starter-security-test`.
5. **Propriétés renommées** → ajouter temporairement
   `spring-boot-properties-migrator` (scope runtime) qui diagnostique et migre à
   l'exécution, à retirer après. `spring.servlet.multipart.*` à re-vérifier via
   le migrator [À CONFIRMER].
6. **Divers sans impact ici** : Undertow retiré, Spring Retry plus géré (non
   utilisé), Authorization Server (non utilisé), probes liveness/readiness
   activées par défaut sur `/actuator/health` (actuator non exposé chez nous —
   cf. CONTRAT.md).
7. **Spring Framework 7 / Jakarta EE 11 / Servlet 6.1** : pas d'API
   `javax.*` dans notre code (Jakarta déjà en 3.3) — vérification faite par
   grep [À CONFIRMER en build].
8. **springdoc** : passer à la version alignée sur la matrice officielle
   (Boot 4.2.x → 3.2.1–3.3.x) ; artifacts swagger renommés (aucun déclaré
   explicitement dans notre pom ✅).

## 4. Chemin de migration recommandé (source : guide officiel)

Le guide exige de **passer d'abord à la dernière 3.5.x** (« Before You Start »)
puis de monter 4.0 → 4.1 → 4.2. Les étapes 3.4/3.5 servent à purger les
dépréciations 3.x (dont `@MockBean` déjà déprécié en 3.4) avant le saut 4.0.

> 3.5.x est EOL OSS mais ne sert ici qu'**d'étape intermédiaire de build**
> (quelques jours, jamais déployé). La version finale déployée est 4.2.x.

| Étape | Version cible | Contenu |
|---|---|---|
| 0 | — | Branche dédiée `migration/boot-4.2` ; CI verte de départ (3.3.0) ; snapshot du scan Trivy |
| 1 | 3.5.x (dernière) | Montée de parent ; remplacer `@MockBean`→`@MockitoBean` partout ; purge des dépréciations signalées ; CI verte |
| 2 | 4.0.x (dernier) | Starters (webmvc/aspectj/flyway/security-test) ou `starter-classic` en pont ; Jackson 3 (`PripeoClient`) ; `@AutoConfigureMockMvc` si besoin ; `spring-boot-properties-migrator` ; springdoc 3.0.x–3.2.x ; CI verte |
| 3 | 4.1.x puis **4.2.x** | springdoc 3.2.1–3.3.x ; retraits des ponts (`classic`, migrator, jackson2 si utilisé) ; CI verte |
| 4 | — | Validation complète : 241+N tests (PostgreSQL/Redis réels), scan Trivy sans nouvelle HIGH/CRITICAL sur les dépendances migrées, fumée app réelle, relecture des logs Hibernate (validate) |

**Validation de fin (critère d'acceptation)** : CI verte sur 4.2.x avec le
même nombre de tests + les nouveaux, job Trivy sans régression nouvelle,
application démarrée en local (Postgres/Redis/MinIO réels) et fumée `mvn verify`
sans `5xx` (LoadSmoke).

## 5. Efforts estimés et risques

- **Gros lot** : la base de tests (≈ toutes les classes slice) passe de
  `@MockBean` à `@MockitoBean` — mécanique mais volumineuse ; à découper en
  sous-commits par domaine.
- Risque moyen : Hibernate 7 + `ddl-auto=validate` sur le schéma Flyway existant
  (5 migrations) — à valider tôt dans l'étape 2 sur base fraîche **et** base
  existante [À CONFIRMER].
- Risque faible : Jackson 3 (1 fichier), propriétés (migrator), springdoc
  (matrice claire).
- Hors périmètre code : MinIO/ClamAV en recette à rejouer après migration
  [hors code, à la charge du propriétaire].

## 6. Décision

- **Ne pas migrer maintenant** (instruction explicite du 30/12/2026).
- Le lot de migration se fera dans une branche dédiée, un commit par étape de
  version, CI verte obligatoire à chaque étape — sur demande du propriétaire.
- En attendant : le job CI Trivy (`scan-dependencies`, non bloquant) signale
  les nouvelles vulnérabilités HIGH/CRITICAL des dépendances 3.3.0 — c'est le
  filet de sécurité pendant la fenêtre sans support OSS.
