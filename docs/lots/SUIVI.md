# SUIVI — Gestion_api (sécurité puis fiabilité)

> Mémoire du projet. Une nouvelle session doit pouvoir reprendre avec ce fichier
> et les LOT_N.md uniquement. Aucun secret, aucune donnée personnelle.
> Tout ce qui n'est pas prouvé par le code, un test ou un run CI est marqué [À CONFIRMER].

## Repères courants

- **Branche de travail** : `arena/7a6b9fc4-gestion-api` (ne jamais pousser sur `main` ;
  resynchronisée sur `main` = merge PR #2 `18ed6e4`, CI `main` verte run `53302869798`)
- **Commit de tête** : `8305935` (fix `RoleActeur.permissions` hors session ;
  docs + ce SUIVI : ce commit)
- **CI** : verte — run GitHub Actions `53336464711`, **201 tests, 0 échec**
  (dont intégration PostgreSQL réel, Redis réel — quota distribué prouvé entre
  **2 compteurs distincts**, garde anti-N+1 `mesCommandes` à 1 requête constante
  petit/grand volume, filtre JWT réel sur acteur détaché — et fumée sous
  charge : app réelle, 100 requêtes concourantes, 0 5xx)
- **Analyse checklist audit (02/01/2027)** : `docs/lots/ANALYSE_CHECKLIST.md` —
  verdict F-01→F-29 sur `8d68eff` (Phase 1 surtout faite, résidus 🟡 listés ;
  Phase 3 endpoints/routes doublées = restant principal ; `ENDPOINTS.md`/
  `CONTRAT.md` absents, gate de validation avant tout nouvel endpoint)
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
| Quota Redis partagé : prouvé seulement avec un compteur unique (LOT 6) | ✅ verrouillé (LOT 7.1) | commit `c1c8aca`, run `53270793972` : **2 compteurs distincts** (2 fabriques/templates, même préfixe) sur Redis réel — l'instance 2 voit/réserve le total de l'instance 1, les deux refusent au plafond global |
| N+1 `mesCommandes` : mesure analytique LOT 2, aucune garde de comptage réel | ✅ garde CI (LOT 7.2) | commit `2cfafdc`, run `53270919818` : `NPlusUnCommandesIntegrationTest` sur PG réel — **1 requête SQL constante** pour 2 puis 25 commandes (comptage via logger `org.hibernate.SQL`) ; bench perf sur volumétrie recette toujours [À CONFIRMER] |

## Prochain lot

**AUCUN prescrit** — cahier initial (étape 0, LOT 1, LOT 2) + LOT 3 (déploiement
vérifié) + LOT 4 (seeds fraîche, quota téléchargements, fix `ResponseStatusException`
masquée en 500) + LOT 5 (i18n contrat français, fumée sous charge) + LOT 6
(43 messages métier externalisés, quota distribué optionnel Redis, procédure
benchmark recette) + LOT 7 (quota Redis prouvé entre 2 compteurs distincts,
garde anti-N+1 `mesCommandes` sur PG réel) : tout est livré, CI verte (200 tests).

Reste [À CONFIRMER], classé par responsable dans LOT_7 § 5 (avec le caractère
bloquant ou non pour la production) : **ops** (secrets, choix/dimensionnement
du compteur + Redis de prod, contrôles de base cible pré-bascule,
provisionnement recette) ; **recette** (H1 déploiement bout-en-bout
MinIO/ClamAV 🔴, H2 benchmark dédié non exécuté, H3 bench N+1 volumétrie
réelle, H4 quota Redis en topologie déployée, H5 dettes 500 générique /
i18n notifications) ; **PSP** (P1/P2 validation bac à sable PRIPEO/PayPal 🔴
pour les paiements réels, P3 anciennes transactions sans `ref_transaction`).
Candidats dev ensuite : mapper IAE/ISE métier vers 4xx, externaliser
succès/notifications.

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
10. Un test mono-instance ne prouve pas un partage : pour un compteur distribué,
    instancier **deux objets compteur avec deux connexions/templates distincts**
    sur la même ressource réelle (même préfixe de clé) et vérifier la visibilité
    croisée des réservations (LOT 7.1).
11. Compter les requêtes SQL réelles sans dépendance : `AppenderBase` logback
    sur le logger `org.hibernate.SQL` (DEBUG forcé pendant la mesure), filtré
    sur la table cible, lignes touchées **dans** la transaction, premier appel
    non compté (chauffe), et contenu lu vérifié avant le comptage — un résultat
    vide ne doit jamais valoir « 0 requête, donc OK » (LOT 7.2).
12. **`@EntityGraph` Spring Data = mode FETCH par défaut** : tout attribut non
    listé devient LAZY, même un `@ElementCollection(EAGER)` du mapping. Tout
    attribut lu **hors transaction** doit être dans le graphe (ex.
    `role.permissions` pour le filtre JWT, `open-in-view=false`) — sinon
    `LazyInitializationException` en production que les tests mockés ne voient
    pas (fix `8305935`, régression `PermissionsHorsSessionIntegrationTest`).
