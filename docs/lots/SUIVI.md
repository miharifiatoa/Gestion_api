# SUIVI — Gestion_api (sécurité puis fiabilité)

> Mémoire du projet. Une nouvelle session doit pouvoir reprendre avec ce fichier
> et les LOT_N.md uniquement. Aucun secret, aucune donnée personnelle.
> Tout ce qui n'est pas prouvé par le code, un test ou un run CI est marqué [À CONFIRMER].

## Repères courants

- **Branche de travail** : `arena/1b1254b7-gestion-api` (ne jamais pousser sur `main`)
- **Commit de tête** : `14b09d9`
- **CI** : verte — run GitHub Actions `52725858848`, **92 tests, 0 échec** (mvn verify)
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
| ddl-auto=update, pas de migrations Flyway | 🔵 ouvert | `application.properties` — lot LOT_1 |
| Verrou paiement / rapprochement PayPal serveur | 🔵 ouvert | non commencé — lot LOT_1 |
| MediaWorker : verrouillage + transaction | 🔵 ouvert | non commencé — lot LOT_1 |
| Suppression d'acteur : dernier admin, Personne partagée | 🔵 ouvert | non commencé — lot LOT_1 |
| N+1 / pagination bornée / index (avec mesures) | 🔵 ouvert | non commencé — lot LOT_1 |

## Prochain lot

**LOT_1 — fiabilité et optimisation** (ne démarrer qu'après validation du
propriétaire). Voir `LOT_0.md` § 6 pour les tâches ordonnées et les critères
de validation.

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
   prend `Set<String>` ; l'enum `Permission` ne contient pas `MEDIA_PUBLIER`).
7. Pas de JDK/Maven local ni d'accès Maven Central dans le sandbox : toute
   validation passe par la CI GitHub Actions.
