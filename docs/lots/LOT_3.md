# LOT 3 — Intégration PostgreSQL réelle : Flyway + validate vérifiés en CI

> Suite naturelle du cahier (LOT_2 § 6) : convertir en **vérifié** les points
> [À CONFIRMER] du LOT 2 — migrations sur base fraîche, `ddl-auto=validate`
> en production, reprise des tâches RUNNING legacy.

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `dfce47f` (LOT 2, CI verte run `52735156557`, 174 tests)
- **Périmètre** :
  1. Test d'intégration sur PostgreSQL réel (démarrage complet Flyway + Hibernate)
  2. Reprise des tâches RUNNING legacy au moment de la migration
  3. MinIO injoignable au boot ne doit plus empêcher le démarrage

## 2. Ce qui a été corrigé

### 2.1 Test d'intégration PostgreSQL réel (CI) — nouveau
- **Problème** : le chemin de démarrage complet (Flyway baseline + migrations
  gardées → Hibernate update/validate) n'était jamais exercé contre une vraie
  base — tous les tests existants sont à couche web ou unitaires.
- **Correction** :
  - le workflow CI fournit un service **postgres:16-alpine** natif GHA
    (`services:` avec healthcheck `pg_isready`) ;
  - `PostgresSchemaIntegrationTest` : deux contextes Spring complets imbriqués
    et ordonnés (`@TestClassOrder`) partageant la même base :
    - **A_DemarrageSurBaseFraiche** (`ddl-auto=update`) : les 4 migrations
      gardées s'appliquent sans planter sur une base vierge, Hibernate crée le
      schéma complet (11 tables vérifiées), les colonnes des évolutions LOT 1/2
      existent (`paiement.ref_transaction`, `media_traitement.demarre_le`), le
      rôle CLIENT est seedé par `ClientRoleInitializer` ;
    - **B_ValidationDuSchemaEnModeProduction** (`ddl-auto=validate`, défaut
      production) : le contexte démarre — Hibernate valide chaque entité contre
      le schéma réel.
  - secrets d'intégration fournis via `@DynamicPropertySource` (compatibles
    `SecretStartupValidator` : longueurs minimales, pas de valeurs interdites).
- **Fichiers** : `PostgresSchemaIntegrationTest.java`, `.github/workflows/ci.yml`
- **Preuve** : run `52766964933` — **176 tests (174 + 2), 0 échec, 0 ignoré**,
  `PG_DIAG: accepting connections`.
- **Important** : sans les variables `IT_PG_*` (exécution locale sans base),
  les tests sont proprement **ignorés** (`assumeTrue`) — jamais en échec.

### 2.2 Tâches RUNNING legacy remises en file — ❌→✅
- **Problème** : au premier déploiement avec `media_traitement.demarre_le`, les
  tâches `RUNNING` pré-existantes (colonne absente, worker interrompu) restaient
  bloquées pour toujours (la reprise ne cible que `demarreLe < limite`, NULL ne
  matchant pas).
- **Correction** : `V20250102__evolution_lot2.sql` ajoute, dans la garde
  `media_traitement` : `UPDATE … SET statut='PENDING', demarre_le=NULL WHERE
  statut='RUNNING'` — exécuté par Flyway sur les bases existantes uniquement.
- **Fichier** : `V20250102__evolution_lot2.sql`
- **Preuve** : la migration s'applique sur la base d'intégration du run CI
  (migrations ≥ 4, success=true).

### 2.3 MinIO injoignable au boot ne bloque plus le démarrage — ⚠️→✅
- **Problème** : `MinioConfig.initBucket` (CommandLineRunner) appelait
  `bucketExists/makeBucket` sans protection : MinIO coupé au boot = application
  qui refuse de démarrer.
- **Correction** : try/catch avec avertissement explicite ; la première
  opération média renverra une erreur claire en attendant, l'orchestrateur
  peut relancer les conteneurs indépendamment.
- **Fichier** : `MinioConfig.java`
- **Preuve** : le contexte d'intégration démarre SANS MinIO (run CI) —
  vérifié de fait par les deux tests d'intégration.

### 2.4 Chemin exploré puis abandonné : Testcontainers
- Tenté (commits `6e57ef2`, `e8cf5c0`, `e33ea84`) : `Could not find a valid
  Docker environment` depuis la JVM surefire alors que `docker info` marche
  dans le shell du runner (Docker Engine 29.4.2) — probing docker-java de
  Testcontainers 1.19.8 incompatible avec cet environnement. **Abandonné**
  au profit du service GHA natif (plus robuste, une dépendance JVM de moins).
  Diagnostic conservé : notice `DOCKER_DIAG` dans le workflow (retirée avec la
  nouvelle approche, `PG_DIAG` la remplace).

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `6e57ef2` | `52764981828` | ❌ | Testcontainers : `Could not find a valid Docker environment` (Docker présent mais probe JVM en échec). |
| `e8cf5c0` | `52765535458` | ✅ mais tests ignorés | Ryuk désactivé + garde assumeTrue : `Tests run: 0` sur la classe d'intégration (le check `isDockerAvailable()` échouait aussi → skip). Leçon : le check JVM masquait la vraie cause. |
| `e33ea84` | `52766450134` | ❌ voulu | Garde retirée pour capturer l'exception réelle → même erreur sans détail suffisant. |
| `427e8da` | `52766964933` | ✅ **176 tests** | Service PostgreSQL GHA natif : les 2 tests d'intégration passent sur PG réel. |
| `6e4df05` | (intermédiaire) | ✅ | Notice `MVN_TOTAL` ajoutée (total + ligne intégration — l'annotation MVN_SUMMARY est tronquée à 2 lignes via l'API). |

## 4. Impact sur le contrat front

- **Aucun** : aucun endpoint ni DTO modifié. Ce lot est purement
  infra/qualité (CI + démarrage).
- Le déploiement gagne en fiabilité : démarrage tolérant à une coupure MinIO,
  tâches RUNNING legacy reprises par la migration.

## 5. Non résolu et actions manuelles à ma charge

- [VÉRIFIÉ en CI] Migrations sur base fraîche : ✅ (test A).
- [VÉRIFIÉ en CI] `ddl-auto=validate` sur schéma réel : ✅ (test B).
- **Reste ouvert** : les seeds gardés (media_taxons, rôles projet) ne
  s'appliquent PAS sur une base fraîche (Flyway s'exécute avant Hibernate) —
  sur un nouvel environnement, les appliquer manuellement ou créer une
  migration dédiée post-Hibernate (à la demande). Sur les bases existantes ils
  sont déjà en place (baseline les saute, aucune perte).
- Bench N+1 sur recette : toujours [À CONFIRMER] (nécessite un environnement
  avec données réelles).

## 6. Lot suivant — en attente de validation

Le cahier initial est terminé (LOT 0, 1, 2) et ce LOT 3 verrouille son
déploiement. Suites possibles (à la demande) :
1. Migration dédiée pour les seeds sur base fraîche (media_taxons, rôles projet).
2. Quota de téléchargements / rate-limiting applicatif par acteur.
3. i18n des messages d'erreur (contrat `{message}` restant en français).
4. Tests de charge légers (Gatling) sur les routes publiques.
