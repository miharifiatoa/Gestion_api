# SUIVI — Gestion_api (sécurité puis fiabilité)

> Mémoire du projet. Une nouvelle session doit pouvoir reprendre avec ce fichier
> et les LOT_N.md uniquement. Aucun secret, aucune donnée personnelle.
> Tout ce qui n'est pas prouvé par le code, un test ou un run CI est marqué [À CONFIRMER].

## Repères courants

- **Branche de travail** : `arena/8ea2cb36-gestion-api` (depuis `e191115` = merge
  PR #1 ; ne jamais pousser sur `main`)
- **Commit de tête (code)** : `cd52082` (docs de ce lot : ce commit)
- **CI** : verte — run final `53286654993`, **2 jobs success** (`verify` :
  **253 tests, 0 échec** PostgreSQL/Redis réels + `scan-dependencies` : Trivy
  HIGH/CRITICAL non bloquant, fonctionnel ; détail dans le log du job).
  Annotations MVN_SUMMARY / MVN_ERRORS / TEST_FAILS mono-lignes.
- **CONTRAT.md créé** (LOT 8, D1-D4 du 02/01/2027) : comportement actuel figé.
- **Drafts créés (Phase 4, validation requise)** : `docs/ENDPOINTS.md`
  (appelants inconnus à trancher §11) et `docs/plan-front.md` (mapping
  F-04/F-26/F-29 [À CONFIRMER]).
- **Workflow** : `.github/workflows/ci.yml` (JDK 21 temurin, `mvn -B verify`,
  job `scan-dependencies` Trivy NON bloquant)

## État des constats

| Constat | État | Preuve |
|---|---|---|
| `/api/auth/register` absent du permitAll (401) | ✅ résolu | commit `fd01c78`, run `52715168573` |
| Test reset password liait le mock `ApplicationEventPublisher` (jamais injecté) | ✅ résolu | commit `fd01c78` (assertion sur le token sauvé) |
| `LoginAttemptSecurityTest` : acteur sans mot de passe → matches false | ✅ résolu | commit `ae83212`, run `52711088010` |
| Register acceptait l'entité `Acteur` brute (mass assignment) | ✅ résolu | commit `3b7b24e` + test `RegisterResetSecurityTest` |
| Limite demandes reset (3/h) + mot de passe ≥ 8 | ✅ résolu | commit `3b7b24e` + test |
| `ActiviteController` sans garde-fou de périmètre (getById/delete/update/add) | ✅ résolu | commit `e0b2b1f` + `ActivitePerimetreSecurityTest` |
| `PersonneController` sans filtrage (données personnelles) | ✅ résolu | commit `e0b2b1f` + `PersonnePerimetreSecurityTest` |
| `MediaController.getOne` sans contrôle de visibilité ; DELETE sans ownership | ✅ résolu | commit `e0b2b1f` + `MediaPerimetreSecurityTest` |
| `AccessDeniedException` → 500 (handler générique) au lieu de 403 | ✅ résolu | commit `e0b2b1f` + `GlobalExceptionHandlerTest` |
| confirmUpload : pipeline non lancé, statut EN_ATTENTE_VALIDATION | ✅ verrouillé | commit `e0b2b1f` + `MediaServiceConfirmUploadTest` |
| Marquage notification : IDOR (sans vérif destinataire) | ✅ résolu (étape 0) | commit `78c26f3` + `NotificationServiceSecuriteTest` |
| Audience ADMIN visible des clients (requête inbox) | ✅ résolu (étape 0) | commit `78c26f3` + `NotificationServiceSecuriteTest` |
| Self-acces client masqué par la règle STAFF_ONLY `/api/acteurs/**` | ✅ résolu (étape 0) | commit `78c26f3` + `ActeurAccesClientSelfTest` |
| confirmUpload sans contrôle auteur/modération | ✅ résolu (étape 0) | commit `78c26f3` + `MediaPerimetreSecurityTest` |
| Taille d'upload jamais plafonnée (`app.upload.max-size-mb` inutilisé) | ✅ résolu (étape 0) | commit `78c26f3` + `MediaServiceConfirmUploadTest` |
| Anciens jetons de reset non invalidés | ✅ résolu (étape 0) | commit `78c26f3` + `RegisterResetSecurityTest` |
| `DB_PASSWORD` avait un défaut « postgres » | ✅ résolu (étape 0) | commit `78c26f3` + `ConfigSecretsTest` |
| Recherche publique limitée à PRET | ✅ (code préexistant) | `SearchController.searchMedias` + `SearchSpecsPretOnlyTest` |
| Bootstrap admin/admin protégé | ✅ (préexistant) | `BootstrapAdminSecurityTest` (5 tests) |
| Limitation des connexions (423) | ✅ (préexistant) | `LoginAttemptSecurityTest` |
| Actuator restreint | ✅ (préexistant + test) | starter absent du pom, fallback `anyRequest` STAFF_ONLY + `ActuatorRestreintTest` |
| Prix du panier utilisé tel quel à la commande (pas de revalidation) | ✅ résolu (LOT 1.1) | commit `6557cf3` + `CommandeServicePassageTest` |
| Refus métier checkout → 500 générique | ✅ résolu (LOT 1.1) | commit `6557cf3` + `CommandeControllerRefusTest` |
| Initiation paiement sans verrou de commande | ✅ résolu (LOT 1.1) | commit `6557cf3` + `PaiementServicePspSimuleTest` |
| Montant PayPal jamais rapproché côté serveur | ✅ résolu (LOT 1.1) | commit `6557cf3`/`eb7c2f8` + `PaiementServicePspSimuleTest` |
| Tests comportement prix/commande/paiement (PSP simulé) | ✅ fait (LOT 1.1) | `TarifServicePrixTest`, `CommandeServicePassageTest`, `CommandeControllerRefusTest`, `PaiementServicePspSimuleTest` |
| ddl-auto=update, pas de migrations Flyway | ✅ résolu (LOT 2) | commit `f71d614` → pom/properties/migrations gardées + `FlywayConfigTest` |
| MediaWorker : verrouillage + transaction | ✅ résolu (LOT 2) | commit worker + `MediaWorkerVerrouTest` (réservation transactionnelle, RUNNING persisté avant travail, reprise des bloqués) |
| Suppression d'acteur : dernier admin, Personne partagée | ✅ résolu (LOT 2) | commit acteur + `ActeurSuppressionProtectionTest` (409 dernier admin, personne partagée conservée) |
| N+1 / pagination bornée / index (avec mesures) | ✅ résolu (LOT 2) | `mesCommandes` 1+N→1 (join fetch), `/api/search/*` plafonné à 50 (`PageablesTest`), index `media_traitement(id_media, statut)` + `SchemaLot2Test` |
| Trois chemins d'audit (AuditService maison + AuditTrailService + Envers) | ✅ résolu (LOT 9, F-23) | commit `61bdfc4`, run `53281292923` (224) |
| Auto-suppression d'acteur possible | ✅ résolu (LOT 9, F-24) | commit `61bdfc4` (409 `erreur.acteur.autosuppression`) |
| `GET /api/commandes/{id}` absent (détail commande) | ✅ résolu (LOT 10, F-03) | commit `b5779f0`, run `53282092449` (241) |
| Endpoints manquants F-09 (notifications POST, acteur actif, groupements, cibles d'accès) | ✅ résolu (LOT 10) | commit `b5779f0` + 5 classes de tests |
| `POST /api/notifications` : défaut TOUS implicite sans destinataire | ✅ résolu (LOT 11) | commit `d533f44`, run `53285491636` (253) + `NotificationServiceAudienceTest` |
| `POST /api/activites/{id}/groupements` : sans permission explicite ni périmètre des groupements | ✅ résolu (LOT 11) | commit `6a17771` (`@PreAuthorize ACTIVITE_WRITE` + `requireGroupement` par id, endpoint + `resolveGroupements`) |
| Contrat montants commandes non verrouillé par test | ✅ confirmé (LOT 11) | commit `c08d651` + `CommandeDtoContratTest` (montantTotal = Σ prixUnitaire × quantite, quantite = 1) |
| Pas de scan CVE en CI | ✅ résolu (LOT 11, non bloquant) | commit `cd52082`, run `53286654993` (job `scan-dependencies` Trivy, tag `v0.36.0` — les tags de l'action sont préfixés `v`) |
| Boot 3.3 hors support OSS ; reco 3.5.x fausse (EOL OSS 30/06/2026) | ⚠️ plan rédigé, migration NON exécutée | commit `bc0e011` + `docs/plan-migration-boot-4.2.md` (cible 4.2.x) |

## Prochain lot

**Phases 2→4 livrées** (directive « enchaîner toutes les phases, drafts en
dernier ») : LOT 9 = F-23 audit unique + F-24 auto-suppression ; LOT 10 = F-03
`GET /api/commandes/{id}` + F-09 (notifications POST, acteur actif, groupements,
cibles d'accès) ; LOT 11 = scan Trivy CI + corrections d'instruction
(audience explicite, ACTIVITE_WRITE + périmètre des groupements) + contrat
commandes verrouillé + plan migration Boot 4.2 + README + drafts
(`ENDPOINTS.md`, `plan-front.md`). Suites proposées (validation requise) :
1. **Accord sur les drafts** : `ENDPOINTS.md` §11 (6 routes à appelants
   inconnus, retrait D3 si sans appelant) + `plan-front.md` §1 (mapping
   F-04/F-26/F-29, libellés de l'analyse §5 hors dépôt) ;
2. **F-05** : validation front des 4 écrans avant branchement `CommandeDto` ;
3. **Lot migration Boot 4.2.x** sur branche dédiée (étapes
   `docs/plan-migration-boot-4.2.md` §4) — sur validation, ne pas improviser ;
4. **F-22/F-16** : recette (hors code).

Reste [À CONFIRMER] : rotations secrets (propriétaire), config prod (ops),
recette MinIO/ClamAV + benchmark, bac à sable PSP, quota Redis multi-instances,
`FLYWAY_BASELINE_VERSION`, applicabilité exacte des CVEs 3.3, libellés
F-04/F-26/F-29, appelants réels des routes `ENDPOINTS.md` §11.

## Leçons CI (à ne pas réapprendre)

1. Les annotations `::error` GHA sont tronquées au premier `\n` → toujours
   livrer le détail sur **une seule ligne** (`tail -N | tr '\n' '|'`).
2. Ne pas mettre `bash -e` implicite avant la capture du statut Maven :
   utiliser `set +e` + `PIPESTATUS[0]`.
3. Stubber un mock **pendant** un stubbing en cours (`when(...).thenReturn(flux())`)
   → `UnfinishedStubbing` : créer l'objet stubbé avant le `when()`.
4. Un `@MockBean ScopeService` est un no-op : les gardes `require*` doivent être
   stubbés explicitement (`doThrow(AccessDeniedException)`) pour tester le 403.
5. `@WebMvcTest` ne charge pas les `@Component` : `AccesGuard` (SpEL
   `@accesGuard`) est importé via `SecurityWebTest`.
6. Vérifier les signatures réelles avant d'écrire les tests (`generateToken`
   prend `Set<String>` ; l'enum `Permission` ne contient pas `MEDIA_PUBLIER` ;
   `PaypalRes.transactionId` est un `Long`).
7. Pas de JDK/Maven local ni d'accès Maven Central dans le sandbox : toute
   validation passe par la CI GitHub Actions.
8. Matcher Mockito sur paramètre **primitif** (`long`) : `any()` renvoie null
   → NPE d'unboxing qui corrompt l'état des matchers **et des tests suivants**
   (`InvalidUseOfMatchers` en cascade) → `anyLong()`.
9. Les `@Value` de champs ne sont pas injectés hors Spring : en test unitaire
   pur, utiliser `ReflectionTestUtils.setField(...)`.
