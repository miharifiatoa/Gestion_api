# LOT 7 — Gardes CI : quota Redis partagé entre compteurs distincts + anti-N+1 mesCommandes

## 1. Point de départ et périmètre

- **Branche** : `arena/7a6b9fc4-gestion-api`
- **Commit de départ** : `e191115` (merge PR #1 dans `main`)
- **Vérification `main` avant démarrage** : PR #1 **MERGED** (merge commit
  `e191115cad37743a2b5e8a40bd84e8ab2fd28071`), CI de `main` **verte** —
  run `52786875706`, conclusion `success`. L'arbre fusionné est celui des
  lots 0→6 (198 tests au run `52785326813`).
- **Périmètre** (tickets repris des § 5/§ 6 des lots précédents) :
  1. Quota Redis : prouver le partage entre **deux compteurs distincts** sur le
     Redis réel du workflow (LOT_6 § 5 : « en VRAI multi-instances » [À CONFIRMER]) ;
  2. Anti-N+1 : garde **CI** sur PostgreSQL réel comptant les requêtes SQL avec
     un petit puis un grand volume — le nombre doit rester constant
     (LOT_2 § 5 / LOT_3 § 5 : mesure analytique, bench recette [À CONFIRMER]).
- **Hors périmètre explicite** : ce lot ne déploie ni topologie multi-instances,
  ni benchmark de charge/perf sur recette. Ces points restent [À CONFIRMER]
  et sont classés au § 5 ci-dessous.

## 2. Ce qui a été corrigé

### 2.1 Quota partagé prouvé entre deux compteurs distincts — nouveau test

- **Limite du test LOT 6** : `RedisQuotaIntegrationTest` exerçait UN seul objet
  `RedisTelechargementCompteur`. Il prouvait le stockage Redis, mais pas que
  deux compteurs distincts (deux processus applicatifs) partagent le même total.
- **Correction** : nouveau test
  `deuxCompteursDistinctsPartagentLeMemePlafond` :
  - **deux** `RedisTelechargementCompteur` construits séparément, avec **deux
    fabriques Lettuce et deux `StringRedisTemplate` distincts** (deux
    connexions indépendantes, comme deux instances déployées), le **même
    préfixe** de clé et le même plafond (3) ;
  - l'instance 1 réserve 2 téléchargements pour l'acteur 42 ;
  - l'instance 2 **voit** ces réservations (`restants(42) == 1`) et porte la
    3e réservation globale ;
  - les **deux** instances refusent ensuite (`essayerReserver == false`,
    `restants == 0` des deux côtés) ; un autre acteur reste libre.
- **Pourquoi le test échoue si chaque compteur garde son propre total** :
  avec un total par instance, `restants` de l'instance 2 vaudrait 3 (et non 1)
  après les 2 réservations de l'instance 1, et surtout la réservation de
  l'instance 1 après la 3e globale **réussirait** au lieu d'être refusée.
- **Fichier** : `RedisQuotaIntegrationTest.java` (+61 lignes, helpers de
  fabrique/template séparés, factorisés en méthodes statiques privées).
- **Preuve** : run `53270793972`, commit `c1c8aca` — ✅ **199 tests**
  (198 + 1), 0 échec, **0 ignoré** (le test tourne bien sur le Redis réel
  du workflow, pas en mode ignoré).

### 2.2 Garde anti-N+1 `mesCommandes` sur PostgreSQL réel — nouveau test

- **Limite LOT 2** : le passage 1+N → 1 requête (`findByActeurAvecLignes`,
  join fetch) reposait sur un comptage **analytique** ; aucun test ne
  verrouillait le nombre de requêtes réellement émises, et le bench sur
  recette restait [À CONFIRMER].
- **Correction** : nouveau `NPlusUnCommandesIntegrationTest` (PostgreSQL réel
  du workflow CI, contexte Spring complet `ddl-auto=update`, même pattern
  `@DynamicPropertySource` que les autres tests d'intégration) :
  - données insérées en JDBC direct (aucun effet de bord JPA/audit pendant
    la mesure), avec des acteurs uniques par exécution
    (**petit volume : 2 commandes × 3 lignes ; grand volume : 25 × 3**) ;
  - appel réel à `CommandeService.mesCommandes()` (authentification posée
    dans le `SecurityContext`, comme en requête), lignes **touchées dans la
    transaction** de mesure (`TransactionTemplate`) — un chargement
    paresseux parasite émettrait sa requête à ce moment-là et serait compté ;
  - comptage des requêtes SQL Hibernate via un `AppenderBase` logback branché
    sur le logger `org.hibernate.SQL` (niveau DEBUG forcé pendant la mesure),
    filtrées sur « commande » (les requêtes des workers sur d'autres tables
    sont ignorées) ; un premier appel non compté sert de chauffe
    (plans de requêtes Hibernate) ;
  - **avant** le comptage, le test vérifie que toutes les commandes/lignes
    attendues ont bien été lues — un résultat vide ne peut pas passer en vert ;
  - nettoyage des données de test en `finally`.
- **Assertion centrale** : nombre de requêtes **constant** quel que soit le
  volume — et égal à **1** (le join fetch LOT 2). Si le join fetch disparaît,
  le chargement paresseux émet 1 requête par commande (petit volume : 1+2,
  grand volume : 1+25) et le test échoue.
- **Fichier** : `NPlusUnCommandesIntegrationTest.java` (nouveau, 207 lignes).
  **Aucune dépendance ajoutée** : logback est déjà présent via les starters
  Spring Boot ; le comptage n'exige ni bibliothèque de proxy JDBC, ni
  extension Hibernate.
- **Preuve** : run `53270919818`, commit `2cfafdc` — ✅ **200 tests**
  (199 + 1), 0 échec, **0 ignoré** (PostgreSQL réel, comptage = 1 dans les
  deux volumes).
- Sans `IT_PG_HOST` (local), le test est proprement **ignoré**
  (`assumeTrue`, pattern des lots 3+), jamais en échec.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `e191115` (main) | `52786875706` | ✅ (vérification pré-lot) | PR #1 fusionnée, CI de `main` verte avant ouverture de la branche LOT 7. |
| `c1c8aca` | `53270793972` | ✅ **199 tests** | Tâche 1 : quota Redis partagé entre 2 compteurs distincts (2 fabriques/templates, même préfixe). |
| `2cfafdc` | `53270919818` | ✅ **200 tests** | Tâche 2 : garde anti-N+1 — 1 requête SQL constante pour 2 puis 25 commandes sur PG réel. |

Aucune itération en échec sur ce lot : les deux gardes passent du premier
run. Leçon utile : compter le SQL via le logger `org.hibernate.SQL` (déjà
présent, cf. LOT_2 § 6) suffit — pas de dépendance de comptage à ajouter —
à condition de toucher les lignes dans la transaction, de chauffer un
premier appel non compté, et de filtrer sur la table cible pour ignorer le
bruit des workers planifiés.

## 4. Impact sur le contrat front

- **Aucune rupture, aucun changement de code applicatif** : ce lot n'ajoute
  que deux tests (aucun endpoint, DTO, statut HTTP ou message modifié).
- Comportements verrouillés, inchangés côté client :
  - quota de téléchargements : **429** `{"message": …}` au-delà du plafond —
    désormais prouvé **global** entre compteurs distincts quand
    `app.telechargement.compteur=redis` (LOT 6) ; sans redis, comportement
    mémoire LOT 4 inchangé ;
  - `GET /api/commandes` (`mesCommandes`) : historique servi en **1 requête**
    (join fetch LOT 2), réponse identique.
- Les deux tests sont ignorés proprement hors CI (variables `IT_REDIS_HOST` /
  `IT_PG_HOST` absentes) : aucun impact sur le développement local.

## 5. Non résolu et actions manuelles à ma charge

Points restants, classés par responsable. « Bloquant » = bloque la mise en
production (du périmètre concerné) tant qu'il n'est pas levé ; la raison est
donnée pour chaque ligne. Tout ce qui n'est pas prouvé reste [À CONFIRMER].

### 5.1 Ops

| Point | Bloquant prod ? | Raison |
|---|---|---|
| Fournir les secrets d'environnement (`DB_PASSWORD`, `JWT_SECRET`, `OTP_SECRET`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`) | 🔴 **Bloquant** | Sans eux, l'application refuse de démarrer (`SecretStartupValidator`, LOT_0 § 2.7) : aucun déploiement possible. |
| Décider et dimensionner le compteur de quota : `TELECHARGEMENT_MAX_PAR_HEURE`, et si multi-instance, provisionner un Redis de production (`TELECHARGEMENT_COMPTEUR=redis`, `SPRING_DATA_REDIS_HOST/PORT`) | 🔴 **Bloquant si > 1 instance** ; non bloquant si mono-instance assumée | En mémoire, N instances = plafond réel N × max/heure par acteur (LOT_4 § 5) : la limite anti-scraping n'est garantie que partagée (Redis, prouvée LOT 7 § 2.1 entre compteurs — la topologie déployée reste [À CONFIRMER], cf. recette H4). |
| Vérifier la base cible avant bascule : baseline Flyway appliquée (`FLYWAY_BASELINE_VERSION`), colonne `paiement.ref_transaction` présente ou migration `V20250102` appliquée, tâches `RUNNING` legacy reprises, index `media_traitement(id_media, statut)` | 🔴 **Bloquant (contrôle pré-déploiement)** | `ddl-auto=validate` (défaut prod) fait échouer le démarrage si le schéma réel diverge des entités ; des `RUNNING` orphelins bloquent des traitements média (LOT_2 § 5 → migration LOT_3). Le doublon d'index possible en dev (`DDL_AUTO=update`) est en revanche **non bloquant** (neutre fonctionnellement, LOT_2 § 5). État réel de la base cible : [À CONFIRMER] tant que ce contrôle n'a pas tourné dessus. |
| Provisionner l'environnement de recette dédié (application + PostgreSQL + MinIO + socket ClamAV) | 🔴 **Bloquant indirect** | Sans environnement, les validations recette H1–H3 ci-dessous sont impossibles — elles restent donc [À CONFIRMER] par construction. |

### 5.2 Recette

| Point | Bloquant prod ? | Raison |
|---|---|---|
| **H1.** Valider un déploiement de recette bout-en-bout : MinIO réel (URLs présignées), pipeline média complet incluant **ClamAV** (socket absent en CI, LOT_0 § 5) | 🔴 **Bloquant** | C'est le chemin cœur (upload → traitement → téléchargement) ; en CI il n'est exercé qu'avec mocks/absences. Une panne découverte en production rendrait les médias intraitables. [À CONFIRMER] tant que la recette ne l'a pas exercé. |
| **H2.** Exécuter le benchmark dédié (`docs/benchmark_recette.md`, non exécuté) et valider ses critères d'acceptation (p95 proposés, [À CONFIRMER]) | 🟠 **Bloquant avant montée en charge / dimensionnement** ; non bloquant pour une mise en production initiale à charge maîtrisée | La fumée CI (100 requêtes, LOT_5) et les gardes LOT 7 prouvent la non-régression et la constance structurelle, **pas** la capacité. Sans ces mesures, tout dimensionnement de production serait deviné. |
| **H3.** Bench N+1 sur volumétrie réelle de recette (pgBadger / logs SQL) | 🟢 **Non bloquant** | Le risque de régression structurelle est verrouillé en CI (LOT 7 § 2.2 : 1 requête constante, petit et grand volume, PG réel). Le bench recette ne confirmerait que la performance à volume réel — pas une correction. Reste [À CONFIRMER] comme mesure, pas comme garde. |
| **H4.** Valider le quota Redis en **topologie réellement déployée** (plusieurs instances du service derrière un répartiteur, Redis provisionné par ops) | 🔴 **Bloquant pour garantir le plafond global en production multi-instance** | LOT 7 prouve le partage entre deux compteurs distincts sur un Redis CI éphémère ; il ne prouve ni la configuration du répartiteur, ni la persistance/HA du Redis de production. Si la production déploie en mono-instance, ce point devient non bloquant (cf. ops). [À CONFIRMER] d'ici là. |
| **H5.** Constat recette des dettes de contrat connues : `IllegalArgumentException`/`IllegalStateException` métier encore masquées en 500 générique par le catch-all (LOT_6 § 5) ; messages de succès et textes de notifications non externalisés en clés i18n | 🟢 **Non bloquant pour le go-live maîtrisé** | Dégradation de contrat documentée (500 au lieu d'un 4xx `{"message"}` sur des entrées invalides), sans perte de données ni faille prouvée ; les textes français du contrat restent inchangés. À traiter avant une exposition large (lot suivant candidat, § 6). |

### 5.3 PSP (PRIPeo / PayPal)

| Point | Bloquant prod ? | Raison |
|---|---|---|
| **P1.** Valider contre le **bac à sable PRIPEO** que `GET /transaction/{transaction_id}` accepte l'identifiant renvoyé par `POST /paypal/creer-commande` et permet le rapprochement serveur montant/devise (LOT_1 § 5) | 🔴 **Bloquant pour le parcours paiement PayPal réel** | Tout le rapprochement anti-fraude LOT 1 repose sur cette hypothèse de contrat PSP, aujourd'hui testée uniquement avec un PSP **simulé**. Si le bac à sable répond autrement : paiements en `ANOMALIE`, commandes bloquées en `EN_ATTENTE_PAIEMENT`, aucun droit de téléchargement — recettes bloquées. [À CONFIRMER] tant que le sandbox n'a pas répondu. |
| **P2.** Valider les parcours PSP réels complets (création, capture, expiration/rapprochement programmé) et provisionner les accès sandbox/credentials (`PRIPEO_API_KEY`, clés Stripe/PayPal) | 🔴 **Bloquant pour activer les paiements réels** (non bloquant pour déployer le code) | Même raison que P1, étendue à l'ensemble des appels PSP réels : seul le comportement simulé est prouvé en CI. |
| **P3.** Paiements PayPal créés **avant** ce déploiement, sans `paiement.ref_transaction` : rapprochement automatique impossible (chemin historique conservé, LOT_1 § 5) | 🟢 **Non bloquant** | Impact limité aux transactions antérieures au déploiement ; fallback manuel documenté et couvert par un test. |

## 6. Lot suivant — AUCUN prescrit

Le périmètre du lot 7 est livré et la CI est verte (**200 tests**, dont les
deux gardes sur services réels du workflow). Les suites envisageables, à
reprendre dans l'ordre du § 5 (les 🔴 d'abord) :

1. Validation PSP en bac à sable (P1/P2) — responsabilité PSP, prérequis ops ;
2. Déploiement de recette bout-en-bout MinIO/ClamAV + benchmark dédié
   (H1/H2) — recette, sur l'environnement provisionné par ops ;
3. Topologie multi-instance réelle du quota Redis (H4) — ops ;
4. Mapper les `IllegalArgumentException`/`IllegalStateException` métier
   vers des 4xx dédiés (H5) — développement ;
5. Externaliser messages de succès et notifications en clés i18n (H5) —
   développement.
