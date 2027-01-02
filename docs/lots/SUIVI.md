# SUIVI — Gestion_api (sécurité puis fiabilité)

> Mémoire du projet. Une nouvelle session doit pouvoir reprendre avec ce fichier
> et les LOT_N.md uniquement. Aucun secret, aucune donnée personnelle.
> Tout ce qui n'est pas prouvé par le code, un test ou un run CI est marqué [À CONFIRMER].

## Repères courants

- **Branche de travail** : `arena/1b1254b7-gestion-api` (ne jamais pousser sur `main`)
- **Commit de tête** : `3e5a92b` (LOT 8 ; docs : ce commit)
- **CI** : verte — run GitHub Actions `53278585638`, **223 tests, 0 échec**
  (PostgreSQL/Redis réels en CI ; fumée sous charge : app réelle, 0 5xx)
- **CONTRAT.md créé** (LOT 8, D1-D4 du 02/01/2027) : comportement actuel figé.
- **Workflow** : `.github/workflows/ci.yml` (JDK 21 temurin, `mvn -B verify`,
  annotations MVN_SUMMARY / MVN_ERRORS mono-ligne via `tr '\n' '|'` — indispensable :
  les annotations GHA sont tronquées au premier saut de ligne)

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

## Prochain lot

**LOT 8 livré** (CONTRAT.md D1-D4, résidus Phase 1 F-14/F-12/F-07/F-08/F-10/F-20,
nettoyages F-21 — D3). Suites proposées (ordre analyse §7, validation requise) :
1. Phase 2 : F-24 refus d'auto-suppression → F-23 audit unique + retrait Envers →
   F-22/F-16 (recette, hors code) ;
2. Phase 3 : après validation du draft `ENDPOINTS.md` (usages front réels) :
   F-03 `GET /api/commandes/{id}` → F-09 un endpoint à la fois ;
3. Phase 4 : scan CVE en CI + évaluation Boot 3.3.0 → README back → plan front
   (F-04/F-26/F-29) avec accord avant code.

Reste [À CONFIRMER] : rotations secrets (propriétaire), config prod (ops),
recette MinIO/ClamAV + benchmark, bac à sable PSP, quota Redis multi-instances,
F-05 branchement CommandeDto (validation front des 4 écrans).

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
