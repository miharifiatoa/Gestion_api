# LOT 11 — Phase 4 : scan CI, corrections d'instruction, contrat commandes, docs

## 1. Point de départ et périmètre

- **Branche** : `arena/8ea2cb36-gestion-api`, départ après Phase 3 (`b5779f0`,
  CI `53282092449` ✅ 241 tests).
- **Instructions du propriétaire** (30/12/2026) :
  1. terminer la Phase 4 (scan CI, README, `ENDPOINTS.md`, plan front) ;
  2. deux corrections **avec un test chacune** : audience explicite sur
     `POST /api/notifications` ; permission d'écriture + périmètre des
     groupements sur `POST /api/activites/{id}/groupements` ;
  3. corriger la reco Spring Boot (3.5 plus maintenue OSS) — vérifier aux
     sources officielles, rédiger un plan de migration 4.2 **sans migrer** ;
  4. confirmer le contrat commandes (`montantTotal`, `prixUnitaire`,
     `quantite`) par un test, corriger sinon ;
  5. fichier de lot + `SUIVI.md`.
- **Bornes** : push sur la branche uniquement, pas de fusion, arrêt après CI
  verte.

## 2. Ce qui a été corrigé

### 2.1 Scan Trivy en CI (Phase 4) — ❌→✅
- Job `scan-dependencies` dans `.github/workflows/ci.yml` :
  `aquasecurity/trivy-action@v0.36.0`, `scanners: vuln`, `vuln-type: library`,
  `severity: HIGH,CRITICAL`, `exit-code: '0'` + `continue-on-error: true` →
  **non bloquant** (le scan signale, ne bloque jamais la fusion).
- Itération : première référence `@0.28.0` **invalide** (les tags de l'action
  sont préfixés `v` ; le job échouait sans faire échouer le run grâce à
  `continue-on-error`) → corrigé en `@v0.36.0` (dernier tag réel, vérifié via
  l'API GitHub `repos/aquasecurity/trivy-action/tags`).
- Leçon appliquée : le fichier réel a été lu AVANT le patch (le premier essai
  de session par ancrage supposé avait échoué sans toucher au fichier).

### 2.2 `POST /api/notifications` — audience explicite obligatoire — ❌→✅
- `NotificationService.creerDepuis` : sans `idDestinataire`,
  `audience` **absente ou vide → IAE (400)** ; plus aucun défaut `TOUS`
  (une diffusion large ne peut plus être le résultat d'un oubli).
  `TOUS` reste possible **explicitement** ; avec `idDestinataire` → direct,
  audience ignorée.
- Test : `NotificationServiceAudienceTest` (6 cas sur le service réel : refus
  sans audience/vide/inconnue + enregistrement ADMIN/TOUS explicites + direct).

### 2.3 `POST /api/activites/{id}/groupements` — permission + périmètre — ❌→✅
- `@PreAuthorize("hasAnyAuthority('ACTIVITE_WRITE','ALL')")` explicite (la règle
  URL STAFF_ONLY seule laissait passer tout staff en lecture).
- **Périmètre de CHAQUE groupement** : `scope.requireGroupement(id)` sur chaque
  id trouvé (403 `{message}` sinon) — dans l'endpoint ET dans
  `resolveGroupements` (donc aussi `POST /programmes/{idP}/activites` et
  `PUT /activites/{id}` qui partagent le résolveur).
- Tests : `staffSansActiviteWrite_repond403`,
  `groupementHorsPerimetre_repond403EtNeSauvegardePas`
  (`F09ActiviteGroupementsEndpointTest`, stubs varargs ACTIVITE_WRITE) et
  `addActivite_groupementHorsPerimetre_repond403EtNeSauvegardePas`
  (`ActivitePerimetreSecurityTest`).

### 2.4 Contrat commandes confirmé (aucune correction nécessaire) — ✅
- `CommandeDtoContratTest` (3 tests) : `montantTotal = Σ (prixUnitaire ×
  quantite)` ; chaque ligne expose `quantite = 1` et son `prixApplique` ;
  `montantTotal` = total stocké (figé après revalidation tarifaire).
- Pourquoi c'est correct : `CommandeService.passer()` calcule
  `total = Σ prix revalidé × quantité` (preuve amont `CommandeServicePassageTest`)
  et le panier ne produit que des lignes de quantité 1
  (`PanierService.ajouter` fige `quantite=1`, refuse le doublon média+licence,
  aucun endpoint ne modifie la quantité). Le DTO code `1` en dur : cohérent
  avec l'invariant réel — verrouillé par test au point d'entrée front.

### 2.5 Plan de migration Spring Boot 3.3.0 → 4.2.x (docs, sans migration) — ✅
- Correction de la reco : **3.5.x EOL OSS 30/06/2026** (vérifié sur la page de
  support officielle spring.io) ; 3.3.x sortie du tableau (OSS 30/06/2025).
- Branches OSS supportées au 30/12/2026 : **4.1.x** (→ 2027-07) et **4.2.x**
  (→ 2027-12, version courante 4.2.1) → **cible 4.2.x**.
- Plan en 5 étapes (3.5.x dernière → 4.0 → 4.1 → 4.2) fondé sur le guide de
  migration officiel 4.0 ; changements cassants pertinents pour CE projet :
  `@MockBean/@SpyBean` supprimés (→ `@MockitoBean`, ~toute la base de tests),
  starters modulaires (`webmvc`, `aspectj`, `starter-flyway`, `security-test`),
  Jackson 3 (**1 seul fichier** concerné : `PripeoClient`),
  `@AutoConfigureMockMvc`, springdoc → 3.2.1–3.3.x (matrice officielle),
  `spring-boot-properties-migrator`.
- **Aucune migration exécutée** (instruction). Document :
  `docs/plan-migration-boot-4.2.md`.

### 2.6 README back — nouveau
`README.md` : stack, démarrage, secrets obligatoires (`DB_PASSWORD`,
`JWT_SECRET`, `MINIO_*`, `BOOTSTRAP_SECRET` — pas de valeur par défaut
silencieuse), tests d'intégration (`IT_PG_*` / `IT_REDIS_*`), CI (verify +
Trivy), liens docs. Aucun secret, aucune valeur sensible.

### 2.7 Drafts (en dernier, conformément à la directive)
- `docs/ENDPOINTS.md` (DRAFT) : inventaire complet des routes depuis le code
  (contrôleurs + `SecurityConfig`), conventions, routes ajoutées (LOT 8,
  Phases 2→4) et supprimées (F-21), **appelants inconnus à trancher §11**.
- `docs/plan-front.md` (DRAFT) : impact front des évolutions, phases proposées
  A→D, mapping **F-04/F-26/F-29** [À CONFIRMER — libellés de l'analyse §5 hors
  dépôt] ; gate « accord avant code » maintenu.
- `docs/lots/LOT_9.md` (Phase 2), `LOT_10.md` (Phase 3), `LOT_11.md` (ci-présent)
  + `SUIVI.md` mis à jour.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `aa07879` | `53285191770` | ✅ 241 tests + job `scan-dependencies` | YAML workflow validé par ce run même. |
| `d533f44` / `6a17771` / `c08d651` | `53285491636` | ✅ **253 tests** | 3 corrections poussées ensemble (commits distincts) : 241 + 6 (audience) + 2 (endpoint groupements) + 1 (périmètre création) + 3 (contrat commandes). |
| `bc0e011` | — | — | Plan migration Boot 4.2 (docs). |
| `41ca8f1` | — | — | README back (docs). |
| `69e09c3` | — | — | Drafts ENDPOINTS.md + plan front (docs). |
| (docs de ce lot : LOT_9/10/11 + SUIVI) | run du push | pipeline identique, aucun changement code | |
| `e43d36f` | `53286352359` | ✅ **253 tests** + scan-dependencies ❌ non bloquant | Le tag `trivy-action@0.28.0` n'existe pas (tags **préfixés `v`**) → fix au commit suivant. |
| `cd52082` | `53286654993` | ✅ **2 jobs success** (verify + scan-dependencies) | Scan Trivy réellement exécuté (détail des vulnérabilités dans le log du job). Leçon : vérifier l'exactitude du tag d'une action GHA (api repos/…/tags) AVANT de l'épingler. |

Leçon appliquée : patch par ancrage lu dans le fichier réel (la tentative de
session précédente, par ancrage supposé, avait échoué SANS modifier le fichier).

## 4. Impact sur le contrat front

- **`POST /api/notifications`** : CHANGEMENT DE CONTRAT (endpoint créé en
  Phase 3, consommateur front attendu dans l'écran admin) — sans destinataire,
  `audience` est désormais **obligatoire** ; requête sans audience → 400
  `{message}`. Consommateurs actuels : aucun confirmé [À CONFIRMER].
- **`POST /api/activites/{id}/groupements`** : les staffs sans `ACTIVITE_WRITE`
  passent de « permis (régle URL) » à **403** ; les groupements hors périmètre
  → **403**. `POST /programmes/{id}/activites` et `PUT /activites/{id}` :
  403 si un groupement du corps est hors périmètre.
- **Contrat commandes** : inchangé et maintenant verrouillé par test
  (`montantTotal = Σ prixUnitaire × quantite`, `quantite = 1`).
- Scan CI, README, plan Boot, drafts : aucun impact HTTP.
- Le détail front est consolidé dans `docs/plan-front.md` §0.

## 5. Non résolu et actions manuelles à ma charge

- **Migration Boot 4.2.x** : plan prêt, NON exécutée (instruction « ne migre pas
  encore ») ; en attendant, fenêtre sans support OSS 3.3 (mitigation : scan
  Trivy non bloquant).
- **F-05** : gate écrans front (`CartPage`, `CheckoutPage`, `CommandesTab`,
  `PaymentStatus`) — toujours ouvert.
- **Appelants inconnus** : `docs/ENDPOINTS.md` §11 (6 routes à trancher avec le
  front, suppression D3 si sans appelant).
- **F-04/F-26/F-29** : libellés exacts hors dépôt — mapping [À CONFIRMER] dans
  `docs/plan-front.md` §1 ; accord du propriétaire requis avant code front.
- F-22/F-16 (recette), rotation secrets, PSP sandbox, config prod, recette
  MinIO/ClamAV, quota Redis multi-instances, `FLYWAY_BASELINE_VERSION`,
  applicabilité exacte des CVEs 3.3 [À CONFIRMER].

## 6. Lot suivant — proposé (validation requise)

1. **Accord propriétaire sur les drafts** : `ENDPOINTS.md` §11 (appelants
   inconnus) + `plan-front.md` §1 (mapping F-xx) — puis trancher les retraits.
2. **F-05** : validation front des 4 écrans avant branchement `CommandeDto`.
3. **Lot migration Boot 4.2.x** sur branche dédiée (étapes du plan §4), sur
   validation du propriétaire.
4. **F-22/F-16** : recette (hors code).
