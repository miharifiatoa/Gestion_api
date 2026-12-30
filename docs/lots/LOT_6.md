# LOT 6 — Suites proposées après LOT 5 : i18n métier + quota distribué + benchmark recette

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `72ba86d` (LOT 5, CI verte run `52779778841`, 192 tests)
- **Périmètre** (suites proposées au § 6 du LOT_5 et enchaînées sur « continuer ») :
  1. Externalisation des messages métier en clés i18n (contrat français inchangé)
  2. Quota de téléchargements distribué optionnel (Redis, repli mémoire)
  3. Procédure de benchmark dédié (exécution recette = [À CONFIRMER])

## 2. Ce qui a été corrigé

### 2.1 Externalisation des messages métier — 43 clés erreur.*
- **Périmètre** : les messages qui alimentent le contrat `{message}` du front :
  `PaiementService` (10), `TelechargementController` (2), `MediaEditService` (12),
  `MediaService` (6), `MediaSerieService` (3), `MediaController` (6),
  `FirstAdminService` (1) + clés génériques du LOT 5 (4) et quota (1).
- **Valeurs françaises IDENTIQUES au caractère près** (aucune rupture front, aucun
  test d'assertion de message cassé). Littéraux volontairement conservés :
  invariants internes, données d'entités (désignations), message de succès du
  bootstrap, textes de notifications (candidates à une externalisation future).
- **Infra** : `Messages` (point d'accès unique) + placeholders `{0}` (MessageFormat ;
  sans argument → pas de MessageFormat, apostrophes littérales préservées).
- **BUG RÉEL corrigé au passage (contrat i18n)** : sur un serveur dont la JVM est
  anglophone (runner CI : `Locale.getDefault()` = `en` **sans pays**, `LANG=C.UTF-8`),
  les services répondaient les messages **en anglais** alors que le contrat est
  français. La locale de la JVM ne doit jamais décider : `I18nConfig` impose
  désormais le français par défaut du `LocaleContextHolder` (threads sans contexte),
  le resolver HTTP reste seul juge des négociations (`fr` défaut, `en` explicite).

### 2.2 Quota distribué optionnel (Redis)
- **Limite documentée au LOT 4 § 5 levée** : le compteur mémoire est par instance
  (plafond réel ≤ N × 60/h derrière un répartiteur). Nouveau :
  - interface `TelechargementCompteur` (`essayerReserver`/`restants`, compteur PUR sans message) ;
  - `MemoireTelechargementCompteur` (comportement LOT 4 préservé, défaut) ;
  - `RedisTelechargementCompteur` : ZSet par acteur, fenêtre glissante 1 h,
    **script Lua atomique** (purge + comptage + réservation en un appel serveur :
    pas de course check-then-act entre instances), TTL sur la clé ;
  - sélection `app.telechargement.compteur=memory|redis` (défaut memory :
    **déploiement inchangé**, aucune connexion au démarrage) ;
  - `TelechargementQuotaService` devient orchestrateur : 429 internationalisé ;
    **dégradation passive** si Redis tombe (téléchargement autorisé + WARN).
- **Preuve** : `RedisQuotaIntegrationTest` sur un Redis RÉEL (service GHA
  `redis:7-alpine`, pattern du PostgreSQL d'intégration) : plafond partagé,
  isolation par acteur, TTL, remise par fenêtre glissante (runs verts).

### 2.3 Benchmark dédié (procédure)
- `docs/benchmark_recette.md` : scénarios hey/k6 exacts (lecture publique 50 con./5 min,
  téléchargements authentifiés + quota), critères d'acceptation proposés.
- **[À CONFIRMER] non exécuté** : recette dédiée requise (hors CI mutualisée, hors production).

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `859dec2` | `52782014741` | ❌ compilation | `MediaController` : constructeur explicite — le champ `messages` n'était pas assigné. |
| `2a23344` | `52782499088` | ❌ | Même erreur de compilation (commit quota poussé avant le fix). |
| `457dd3c` | `52782556252` | ❌ 4 tests | Les messages arrivent en ANGLAIS : la JVM CI (`en_US`) résout `messages_en`. |
| `b1360e3` | `52783283714` | ❌ 4 tests | Garde v1 (langue `en` → anglais) : toujours anglais. |
| `25e8aed` | `52784023694` | ❌ 4 tests | Garde v2 (`en` + pays vide → anglais) : **la JVM CI est un `en` SANS pays** — indistinguable d'un `Accept-Language: en`. |
| `0063a9c` | `52784655922` | ❌ (diagnostic) | Annotation `TEST_FAILS` ajoutée (rapports surefire, artefact non téléchargeable) → preuve : « File too large… », « Download quota reached… ». |
| `895578f` | `52785326813` | ✅ **198 tests** | Fix final : défaut FR imposé au `LocaleContextHolder` (app + helpers de test). |

Leçon : **ne jamais décider de la langue d'après la locale JVM** ; le défaut du
`LocaleContextHolder` est posé par l'application (FR), la négociation HTTP seule
peut le surcharger.

## 4. Impact sur le contrat front

- **Aucune rupture** : valeurs françaises identiques, statuts HTTP inchangés.
- Nouveautés : `Accept-Language: en` traduit désormais AUSSI les messages métier
  (43 clés) ; quota 429 : message et plafond identiques, mais le plafond peut
  devenir global exact entre instances si ops active Redis.
- Redis n'est PAS requis : sans `TELECHARGEMENT_COMPTEUR=redis`, rien ne change
  (aucune connexion Redis au démarrage).

## 5. Non résolu et actions manuelles à ma charge

- **[À CONFIRMER]** benchmark : procédure livrée, exécution sur recette à provisionner (`docs/benchmark_recette.md`).
- Quota Redis validé en CI (mono-instance ↔ Redis réel) : la validation en
  VRAI multi-instances reste à faire chez ops [À CONFIRMER].
- Les `IllegalArgumentException`/`IllegalStateException` métier (ex. « Un lien doit
  pointer vers exactement une cible », « Ce média n'est pas en attente de
  validation ») restent masqués par le catch-all → le client voit 500 générique.
  Candidate suite : les mapper vers 4xx dédiés.
- Messages de SUCCÈS et textes de notifications non externalisés.
- `app.telechargement.compteur` / `TELECHARGEMENT_COMPTEUR` à dimensionner côté ops
  (et `SPRING_DATA_REDIS_HOST/PORT` si redis).

## 6. Lot suivant — AUCUN prescrit

Tout le périmètre validé est livré (cahier initial + 4 suites LOT 3 § 6 + 3 suites LOT 5 § 6). Candidates :
1. Mapper IAE/ISE métier vers 4xx (supprimer le 500 générique sur entrées invalides) ;
2. Externaliser notifications/succès en clés i18n ;
3. Exécuter le benchmark recette et consigner les mesures ;
4. Validation quota Redis en multi-instances réel.
