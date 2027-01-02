# LOT 8 — CONTRAT figé + résidus Phase 1 + nettoyages F-21

## 1. Point de départ et périmètre

- **Branche** : `arena/8ea2cb36-gestion-api` (depuis `e191115` = merge PR #1)
- **Déclencheur** : analyse checklist du 02/01/2027 + décisions produit du jour même :
  - **D1** : `CONTRAT.md` consigne le comportement ACTUEL tel quel ;
  - **D2** : garder GPS stripé non-staff, `admin/admin` derrière secret, `/api/auth/status` anonyme, actuator absent (tranche F-06 du §7.2 de l'analyse ANNULÉE) ;
  - **D3** : nettoyages F-21 par suppression directe ;
  - **D4** : premier chantier = résidus Phase 1.
- **Périmètre** : CONTRAT.md + F-14, F-12, F-07, F-08 (+ tests OTP F-17), F-10, F-20, F-21.

## 2. Ce qui a été corrigé

### 2.1 CONTRAT.md — nouveau (D1/D2)
Comportement actuel figé comme contrat : statuts divergents assumés (423 login,
403 notification d'autrui, cap search 50, GPS stripé, actuator absent), contrats
stables (auth, `{message}` i18n, pagination, upload 3 temps, `Idempotency-Key`,
429 quota), écart Testcontainers→services GHA, trajectoire DTO.

### 2.2 F-14 — garde de transition `confirmUpload` — ❌→✅
Re-confirmer un média `EN_ATTENTE_VALIDATION`/`EN_TRAITEMENT`/`PRET` → **409**
`{"message"}` i18n (avant : statut écrasé + re-notification des admins).
`REJETE`/`ECHEC` restent re-confirables (rework). Tests : 2 gardes 409 + rework REJETE.

### 2.3 F-12 — masquage CIN/téléphone par profil — nouveau
- `PersonneDto` : CIN/téléphone masqués (`*` + suffixe 4) pour le staff à
  périmètre ; en clair pour le staff global. `PersonneController` ne sérialise
  plus l'entité (clés JSON conservées, `informationsMasquees` ajouté).
- `ActeurDto.PersonneDto.masquee()` : même règle dans `ActeurController`
  (global OU soi-même → clair). Écritures (POST/PUT) inchangées.

### 2.4 F-07 — JWT révocable — ❌→✅
- `Acteur.tokenVersion` (défaut 0) + migration `V20250103` (garde par table :
  Flyway s'exécute AVANT Hibernate sur base fraîche — même pattern que V20250102).
- `JwtTokenProvider` : claim `tv` (surcharge 6-arg ; 5-arg = 0, compatible).
- `JwtAuthenticationFilter` : claim `tv` ≠ `tokenVersion` → jeton révoqué.
- Incrément : reset-password ET update acteur avec mot de passe fourni.
- Jetons pré-déploiement (sans `tv`) acceptés tant que `tokenVersion = 0`.

### 2.5 F-08 — brute-force compte + IP, audit, tests OTP — ❌→✅
- Deux clés indépendantes dans `LoginAttemptService` : compte (défaut 5) ET
  `ip:` X-Forwarded-For|remoteAddr (défaut 20, `LOGIN_MAX_ATTEMPTS_IP`).
  **423 conservé** (contrat D1). La requête qui atteint le plafond répond 423.
- Chaque échec 401 audité : `LOGIN_ECHEC` / AUTH / idActeur / compte+IP / échec
  (jamais le mot de passe).
- **Tests OTP (zéro → 6)** : demande anti-énumération (code envoyé même à un
  email inconnu = inscription), non-client silencieux, rate limit, banissement
  après `MAX_TENTATIVES`, connexion par code valide (HMAC reproduit en test).

### 2.6 F-10 — erreurs métier plus jamais 500 générique — ❌→✅
`GlobalExceptionHandler` : `IllegalArgumentException` → **400**, `IllegalStateException`
→ **409** ; message i18n du service transmis (déjà externalisé au LOT 6), détail
technique jamais exposé si message vide. Tests handler +2.

### 2.7 F-20 — purge des dépôts EN_ATTENTE expirés — ❌→✅
`MediaOrphanCleaner.purgerDepotsEnAttenteExpires` (hebdo, @Transactional) :
médias `EN_ATTENTE` au-delà de `UPLOAD_PURGE_APRES_HEURES` (défaut 24 h) →
objets MinIO + lignes fichiers/média supprimés. Échec MinIO = warning (l'objet
sera repris par `detectOrphans`), échec DB isolé par média. Auparavant ces
lignes étaient seulement logguées, jamais purgées.

### 2.8 F-21 — nettoyages (D3, suppression directe) — ❌→✅
- **Supprimés** : `POST /api/acteurs/login` (legacy, sans JWT, contournait
  `LoginAttemptService`) + `login`/`loginDto` (sans autre appelant) ;
  doublon d'audit `GET /api/audit` (seul `/api/journal-audit` reste, `AUDIT_READ`).
- **Chemins corrigés** : reprise → `POST /api/admin/reprise/apercu` (nouveau
  `AdminRepriseController`, même garde `MEDIA_PUBLIER`) au lieu de
  `/api/acteurs/api/admin/reprise/apercu` ; séries →
  `GET /api/media-series/media/{idMedia}/series` au lieu de
  `.../api/media-series/api/media/...`.
- Tests : `AdminRepriseControllerTest` (staff `ALL` → `photosEnfilees` ; client → 403).

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `7638ba5` | `53275408445` | ✅ 200 tests | ⚠️ `git add -A` a englobé F-14+F-10 dans le commit CONTRAT (message trompeur, historique non réécrit faute de force-push) — c'est l'écart de discipline du lot. |
| `85cf287` | — | (poussé avec 48189d4) | F-12 masquage. |
| `48189d4` | `53275928441` | ❌ 6 erreurs | `V20250103` : `ALTER TABLE acteur` sans garde → **Flyway s'exécute AVANT Hibernate sur base fraîche** ; + attente masquage fausse ("12"→`****12`, pas 6 `*`). |
| `0ac0a18` / `23cdaa1` | `53276365504` | ✅ 209 | Garde `DO $$ IF EXISTS table AND NOT EXISTS column $$` (pattern V20250102). |
| `4584228` | — | — | F-08 IP + audit LOGIN_ECHEC. |
| `b0f00da` | — | — | Tests OTP (aucun code applicatif). |
| `4e5312f` | `53276933902` | ❌ compilation | Import `AccesService` (package `service`, pas `security`). |
| `b8b8dfd` | `53277218626` | ❌ compilation | `removeObject` checked ; compteurs `long` ; nom complet de la requête OTP (`…OrderByCreeLeDesc`). |
| `79645cc` | `53277509539` | ❌ 6 tests | Attente fausse : la requête qui **atteint** le plafond IP répond déjà 423 ; audit reçoit l'idActeur (acteur trouvé) ; matchers `eq()` sur l'enum (interdiction valeur brute + matcher). |
| `5f1f092` | `53277939428` | ✅ 221 | — |
| `8742aee` | `53278326708` | ❌ compilation | `MEDIA_PUBLIER` absent de `Permission` → `ALL` (même garde URL). |
| `3e5a92b` | `53278585638` | ✅ **223 tests** | — |

Leçons : toujours vérifier l'existence d'une constante d'enum AVANT de la stubber ;
la garde par table des migrations Flyway est OBLIGATOIRE (Flyway avant Hibernate) ;
ne jamais mélanger valeur brute et matcher Mockito.

## 4. Impact sur le contrat front

- **Changements VISIBLES (D3 + durcissements)** :
  - CIN/téléphone masqués pour le staff à périmètre (nouveau) ;
  - `POST /api/acteurs/login` et `GET /api/audit` **disparus** (D3) ;
  - routes reprise et séries **à leurs URLs corrigées** (D3) ;
  - re-confirmer un média soumis/publié → **409** (nouveau) ;
  - `IllegalArgumentException` métier → **400**, `IllegalStateException` → **409** (au lieu de 500) ;
  - verrouillage par IP → 423 après 20 échecs depuis une source (nouveau) ;
  - ancien JWT refusé (401 implicite) après un changement de mot de passe (nouveau).
- **Inchangé** : auth, pagination, upload, `{message}` français, 429 quota.

## 5. Non résolu et actions manuelles à ma charge

- `ENDPOINTS.md` draft (inventaire §5 de l'analyse) : **validation requise avant
  tout code Phase 3** (porte imposée par la checklist).
- F-05 branchement `CommandeDto` : bloqué sur validation front des 4 écrans.
- Les `-` résidus : routes sans appelant connu (`/mon-espace/*`, `/api/search/valeurs`,
  `/api/devises/*`, `EntiteMediaController`, classification) — à trancher avec le front.
- Hors code [À CONFIRMER] : rotation des secrets de l'ancien `application-local`,
  config prod réelle, recette MinIO/ClamAV + benchmark, bac à sable PSP, quota
  Redis multi-instances réel, FLYWAY_BASELINE_VERSION.

## 6. Lot suivant — proposé (validation requise)

Ordre de l'analyse §7 restant :
1. **Phase 2** : F-24 refus d'auto-suppression → F-23 audit unique + retrait Envers
   → F-22/F-16 (recette, hors code) ;
2. **Phase 3** : après validation `ENDPOINTS.md` : F-03 (`GET /api/commandes/{id}`)
   → F-09 un endpoint à la fois ;
3. **Phase 4** : scan CVE en CI + évaluation Boot 3.3.0 → README back → plan front
   (F-04/F-26/F-29) avec accord avant code.
