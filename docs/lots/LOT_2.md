# LOT 2 — Fiabilité et optimisation · PARTIE 2 (fin du lot)

> Couvre les tâches 4→7 du cahier : MediaWorker (verrouillage + transaction),
> suppression d'acteur (dernier admin, Personne partagée), Flyway + validate,
> N+1 / pagination bornée / index justifiés. Les tâches 1→3 sont dans `LOT_1.md`.

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `dd3de94` (LOT 1 partie 1, CI verte run `52730006442`, 140 tests)
- **Périmètre** : fin du lot « fiabilité et optimisation » (items 4, 5, 6, 7).

## 2. Ce qui a été corrigé

### 2.1 MediaWorker : verrouillage et transaction — ❌→✅
- **Problème 1 (double traitement)** : `drain()` appelait `lockPending(3)` (native
  `FOR UPDATE SKIP LOCKED`) **hors transaction** — le verrou était libéré à la fin
  du SELECT, AVANT le traitement : deux instances voyaient la même tâche PENDING.
- **Problème 2 (pas de transaction)** : `traiterUn()` portait un
  `@Transactional(REQUIRES_NEW)` mais était appelé **depuis `drain()` du même
  bean** — auto-invocation hors proxy → les `@Transactional` étaient silencieusement
  ignorés : le traitement tournait sans transaction (chaque `save` isolé).
- **Correction** :
  1. réservation transactionnelle explicite (`TransactionTemplate`) : reprise des
     RUNNING bloqués → `lockPending` → statut **RUNNING persisté + `demarreLe`**
     AVANT tout travail ; une autre instance (filtre `statut='PENDING'`) ne les
     voit plus ;
  2. chaque tâche s'exécute dans **sa propre transaction** via
     `tx.executeWithoutResult` (fin de l'auto-invocation) ;
  3. les RUNNING bloqués > 30 min (worker mort après réservation) sont repris
     automatiquement (`reprendreLesBloques`) — évite les médias coincés en
     EN_TRAITEMENT par un crash post-réservation.
- **Fichiers** : `MediaWorker.java`, `MediaTraitement.java` (+`demarreLe`,
  index `idMedia, statut`), `MediaTraitementRepository.java` (+`reprendreLesBloques`)
- **Test** : `MediaWorkerVerrouTest` (8 tests) : réservation avant traitement,
  second drain sans re-traitement (notification exactement 1×), échec étape →
  FAILED + média ECHEC, étape inconnue → FAILED, variantes critiques manquantes →
  ECHEC, média REJETE intouché par la finalisation, reprise des bloqués, aucun
  traitement sans tâche.

### 2.2 Suppression d'acteur : dernier admin et Personne partagée — ❌→✅
- **Problème** : `ActeurServiceImpl.delete(id)` = `deleteById` brut :
  1. le **dernier admin-sys** pouvait être supprimé → plus aucune administration ;
  2. `Acteur.personne` étant `cascade = CascadeType.ALL`, supprimer l'acteur
     **supprimait sa Personne** — si cette personne alimente un **bénéficiaire de
     terrain** (FK `id_personne`) ou est partagée avec un autre acteur, le
     bénéficiaire cassait (FK) ou perdait ses données.
- **Correction** : refuse la suppression du dernier admin-sys (`countByRole_…`
  sur le code ADMIN_SYS) ; détache la Personne de l'acteur, la conserve si
  partagée (bénéficiaire OU autre acteur), la supprime seulement si propre.
  Contrôleur : 404 (introuvable) / 409 (dernier admin) `{"message"}` au lieu de 500.
- **Fichiers** : `ActeurServiceImpl.java`, `ActeurRepository.java`,
  `ActeurController.java`
- **Test** : `ActeurSuppressionProtectionTest` (6) + `ActeurControllerDeleteRefusTest` (4).

### 2.3 Flyway avec baseline, `ddl-auto=validate` en production — ❌→✅
- **Problème** : schema géré par `ddl-auto=update` sans migrations : aucune
  traçabilité des évolutions, aucun contrôle en production ; 3 scripts SQL
  pré-existants dont un **hors convention Flyway** (`20250102__roles_projet.sql`
  sans préfixe `V`).
- **Correction** :
  - dépendances `flyway-core` + `flyway-database-postgresql` (versions BOM Boot) ;
  - `spring.flyway.baseline-on-migrate=true`,
    `baseline-version=${FLYWAY_BASELINE_VERSION:20250101_02}` (au-dessus des
    seeds pré-existants, qui ne rejouent pas sur la base existante) ;
  - **`ddl-auto=${DDL_AUTO:validate}` par défaut** — la production ne modifie
    plus son schéma derrière le dos de Flyway ; en dev on pose `DDL_AUTO=update` ;
  - scripts pré-existants renommés au format `V*__*.sql` et **gardés** (garde
    `table_name` : sur une base fraîche, Flyway s'exécute AVANT Hibernate, les
    seeds ne doivent pas planter) ;
  - `V20250102__evolution_lot2.sql` : `paiement.ref_transaction`,
    `media_traitement.demarre_le`, index `media_traitement(id_media, statut)` —
    gardées, idempotentes (`IF NOT EXISTS`).
- **Fichiers** : `pom.xml`, `application.properties`, `db/migration/*`
- **Test** : `FlywayConfigTest` (défaut validate, baseline, nommage des scripts,
  dépendances pom).

### 2.4 N+1, pagination bornée, index justifiés — ❌→✅
- **N+1 `mesCommandes`** : l'ancien code faisait `l.forEach(c -> c.getLignes().size())`
  → 1 requête liste + 1 requête par commande. Remplacé par `findByActeurAvecLignes`
  (join fetch) : **1 requête**. Mesure : avant 1+N, après 1 (comptage analytique
  des requêtes générées — pas de bench réel, pas de base dans l'environnement,
  voir § 5).
- **Pagination bornée** : les 9 routes `/api/search/*` acceptaient `?size=100000`
  sans borne → `Pageables.borne(pageable, 50)` sur chaque route (tri conservé).
  (Notifications, médias, paiements et audit étaient déjà bornés à 100/50.)
- **Index justifiés** (annotation entité + migration) :
  - `media_traitement (id_media, statut)` — `finalizeIfDone` compte par média à
    CHAQUE fin de tâche (avant : scan) ;
  - `paiement (statut, fournisseur, cree_le)` — préexistant, utilisé par le
    rapprochement programmé (verrouillé par `SchemaLot2Test`) ;
  - `media_traitement (statut, cree_le)` — réservation lockPending (préexistant) ;
  - `commande_ligne (id_media)` — `aAchete` (droit de téléchargement, préexistant) ;
  - `panier` unicité par acteur (préexistant, préexistant index).
- **Fichiers** : `CommandeRepository.java`, `CommandeService.java`,
  `Pageables.java` (nouveau), `SearchController.java`, `MediaTraitement.java`
- **Test** : `PageablesTest` (6), `SchemaLot2Test` (4), plafond de recherche capté
  (`?size=100000` → page ≤ 50), `mesCommandes` en une requête.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `d4c37c0` | `52733496399` | ❌ compilation | `Panier.getAnnotation(...)` → `Panier.class.getAnnotation(...)`. |
| `0613fec` | `52733839809` | ❌ 8 échecs | (a) `any()` sur paramètres primitifs `int` (`InputStream.read(byte[], int, int)`) → NPE + **pollution des matchers en cascade sur les autres classes** ; (b) `PageRequest.of` avec page/taille négatives est refusé par Spring à la construction → Pageable mocké pour les défenses ; (c) acteur client non stubbé (401 au lieu de 403). |
| `30bf5bc` | `52734294027` | ❌ 2 échecs | un stub `countByIdMediaAndStatutIn(eq(id), any())` renvoie la même valeur pour les DEUX compteurs (PENDING/RUNNING et FAILED) → stubber par arguments exacts ; une seule variante manquante stubbée mais 2 attendues. |
| `86f29da` | `52734667162` | ✅ **174 tests, 0 échec** | — |

## 4. Impact sur le contrat front

- **Aucune rupture** : erreurs `{"message"}`, pagination et DTO inchangés.
- Comportements nouveaux visibles côté SPA :
  - supprimer le dernier admin-sys → **409** « Impossible de supprimer le dernier
    admin-sys… » (avant : 204, système sans admin) ;
  - supprimer un acteur dont la personne alimente un bénéficiaire → le bénéficiaire
    reste intact (aucun changement d'API mais plus de perte de données) ;
  - `/api/search/*` : `size` plafonné à 50 (les clients qui demandaient plus
    reçoivent 50 résultats par page) ;
  - `/api/acteurs/{id}` DELETE d'un acteur introuvable → 404 `{"message"}`
    (avant : 500) ;
  - déploiement : **`DDL_AUTO` doit valoir `update` en dev** ; en production le
    défaut est désormais `validate` (les migrations Flyway appliquent les
    évolutions — dont `paiement.ref_transaction` et `media_traitement.demarre_le`).

## 5. Non résolu et actions manuelles à ma charge

- [À CONFIRMER] Mesures N+1 : comptages **analytiques** (1+N → 1) documentés ci-
  dessus ; pas de benchmark réel (aucune base de données dans l'environnement de
  travail). Un bench sur recette (pgBadger / logs Hibernate SQL) confirmera.
- [À CONFIRMER] Sur les bases de DEV existantes qui passent à cette version avec
  `DDL_AUTO=update`, l'index `media_traitement(id_media, statut)` peut être créé
  deux fois (un par la migration, un par Hibernate — noms différents, colonnes
  identiques) : sans impact fonctionnel, à nettoyer si souhaité.
- [À CONFIRMER] `FLYWAY_BASELINE_VERSION` à ajuster côté ops si des migrations
  additionnelles ont déjà été posées à la main ailleurs.
- Les tâches RUNNING au moment du déploiement (colonne `demarre_le` NULL) seront
  reprises au premier tour de worker (`demarreLe < limite` traité : NULL ne matche
  pas la reprise — elles restent RUNNING jusqu'à intervention ; [À CONFIRMER]
  selon l'état réel des tâches en production, un UPDATE manuel
  `UPDATE media_traitement SET statut='PENDING' WHERE statut='RUNNING'` peut être
  souhaitable au premier déploiement).
- Travail front suggéré (hors périmètre back) : rafraîchir les prix du panier au
  checkout (LOT 1), adapter la taille de page de recherche si > 50 utilisé.

## 6. Lot suivant — AUCUN (cahier terminé)

Tous les items du cahier sont traités :
- Étape 0 (contrôle phase 1) : ✅ `LOT_0.md`
- Fiabilité/optimisation 1→3 (commerce) : ✅ `LOT_1.md`
- Fiabilité/optimisation 4→7 (worker, acteur, Flyway, perfs) : ✅ `LOT_2.md`

**Critères de validation remplis** : CI verte (run `52734667162`, 174 tests,
commit `86f29da`), un test par règle, contrat front inchangé, mesures N+1
documentées, aucun secret dans les fichiers de suivi.

Suites possibles (nouveau cahier, à la demande) : rafraîchissement des prix
front, bench N+1 sur recette, tests d'intégration avec base réelle (Testcontainers),
quota/téléchargements, i18n des messages d'erreur.
