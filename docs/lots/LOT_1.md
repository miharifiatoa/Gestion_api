# LOT 1 — Fiabilité et optimisation · PARTIE 1 (commerce)

> Le lot « fiabilité » (tâches 1→7 du cahier) a été découpé. Cette partie couvre
> les tâches **1, 2 et 3** (tests de comportement commerce, tarif revalidé à la
> commande, verrous paiement et rapprochement PayPal). Les tâches 4→7
> (MediaWorker, suppression d'acteur, Flyway, N+1) restent au LOT 2.

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `159aaa1` (LOT 0 doc, CI verte run `52726437402`, 92 tests)
- **Périmètre** :
  1. Tests du comportement actuel : prix, commande, paiement avec PSP simulé
  2. Tarif revalidé à la commande (vente, licence, consentement)
  3. Verrou à l'initiation du paiement et rapprochement PayPal côté serveur
- **PSP simulé** = `PripeoClient` mocké (aucun appel réseau en test) ;
  `TransactionTemplate` sur `PlatformTransactionManager` mocké pour l'unitaire.

## 2. Ce qui a été corrigé

### 2.1 Tarif revalidé à la commande (vente, licence, consentement) — ❌→✅
- **Problème** : `CommandeService.passer()` additionnait les prix **figés à
  l'ajout** du panier (`PanierLigne.prixUnitaire`). La javadoc de `PanierService`
  prétendait « le checkout refait la vérification » — faux : seul le statut PRET
  était vérifié. Entre l'ajout au panier et la commande, un admin peut avoir
  changé le tarif, désactivé la licence, retiré le média de la vente ou retiré
  le consentement → commande au prix obsolète ou sur un média non vendable.
- **Correction** : `passer()` appelle `TarifService.calculer(idMedia, codeLicence)`
  pour chaque ligne — qui contrôle à nouveau la vendabilité (PRET, non supprimé,
  `enVente`), le consentement (personne/mineur identifié → consentement requis),
  la licence (connue, active, coefficient valide) — et applique le prix
  **recalculé** (base × coefficient). Total = Σ prix revalidés × quantité ;
  lignes de commande en `prixApplique` revalidé. Le `mediaRepo` devenu inutile
  a été retiré du service.
- **Fichiers** : `CommandeService.java`
- **Tests** : `CommandeServicePassageTest` (prix changés 10→12 et 5→6 : total 18.00,
  lignes en prix revalidé ; ligne non vendable → commande refusée **sans
  sauvegarde ni vidage du panier** ; licence absente → fallback WEB).

### 2.2 Refus métier du checkout → 4xx `{"message"}` (fini les 500) — ⚠️→✅
- **Problème** : « Panier vide », « Consentement manquant », « Licence inconnue »,
  « Commande introuvable » remontaient en `IllegalState/IllegalArgumentException`
  jusqu'au handler générique → **500** « Erreur interne du serveur ».
- **Correction** : `CommandeController.passer()` mappe `IllegalArgumentException`
  → 400, `IllegalStateException` → 409, `SecurityException` → 401 (toujours
  `{"message": …}`) ; `confirmer()` mappe « Commande introuvable » → 404.
- **Fichier** : `CommandeController.java`
- **Test** : `CommandeControllerRefusTest` (409 panier vide, 400 licence, 200
  passage nominal, 404 confirmation inconnue, 403 sans PAIEMENT_WRITE).

### 2.3 Verrou à l'initiation du paiement — ❌→✅
- **Problème** : `preparer()` lisait la commande sans verrou : deux initiations
  concurrentes (clés d'idempotence différentes, deux fournisseurs) pouvaient
  créer des paiements EN_ATTENTE en parallèle et affecter la référence
  `SOLO-%06d` en course.
- **Correction** : `preparer()` charge la commande via
  `commandes.findForUpdate(idCommande)` (PESSIMISTIC_WRITE) — les initiations
  sont sérialisées par commande, le verrou étant porté par la transaction de
  préparation (`tx.execute`).
- **Fichiers** : `PaiementService.java` (la requête verrouillée existait déjà)
- **Test** : `PaiementServicePspSimuleTest` — initiation idempotente par clé
  (même clé → même paiement, PSP non rappelé), refus commande d'un autre acteur
  (404), commande non payable (409), PayPal désactivé (422), PSP non configuré
  (503), montant invalide (422).

### 2.4 Rapprochement PayPal côté serveur — ❌→✅
- **Problème** : pour la CARTE, `finaliser()` vérifiait le montant réellement
  débité (écart → ANOMALIE). Pour PayPal, `capturer()` appelait
  `finaliser(p, null, null, null, null)` : **aucune vérification du montant
  capturé** ; et si la réponse de capture se perdait, aucune reprise n'existait.
- **Correction** :
  - `Paiement` gagne `ref_transaction` (colonne nullable) : le
    `transactionId` PayPal renvoyé par PRIPEO à la création est stocké ;
  - `capturer()` : après une capture « reussi », `pripeo.transaction(txId)`
    vérifie montant/devise/référence via `finaliser()` (écart → ANOMALIE,
    commande inchangée, « remboursement à prévoir ») ; sans `refTransaction`
    (paiements antérieurs), le chemin historique est conservé pour ne pas
    bloquer un paiement déjà capturé ;
  - `verifier()` réconcilie aussi un paiement PayPal EN_ATTENTE dont la capture
    a réussi chez le PSP sans que la réponse nous parvienne ;
  - `reconcilier()` (programmée, 60 s) traite les PayPal en attente via la
    nouvelle requête `PaiementRepository.lockPaypalEnAttente` (native, SKIP
    LOCKED, `ref_transaction IS NOT NULL`).
- **Fichiers** : `Paiement.java`, `PaiementService.java`, `PaiementRepository.java`
- **Test** : `PaiementServicePspSimuleTest` (capture OK → montant vérifié → PAYEE ;
  écart → ANOMALIE + commande inchangée ; sans transactionId → CONFIRME historique ;
  verifier réconcilie ; réconciliation programmée finalise ; expiration 24 h →
  ANNULEE + paiements EXPIRE ; remboursement 409/OK).

### 2.5 Tests de comportement (conserve l'existant, base du filet de sécurité)
- **`TarifServicePrixTest`** (10 tests) : prix = base × coefficient (surcharge
  média prioritaire, sinon TarifBase du type) ; refus : consentement manquant
  (personne ou mineur), média non PRET/supprimé, licence inactive/inconnue,
  média retiré de la vente, coefficient invalide.
- **`CommandeServicePassageTest`** (9 tests) : total/lignes/panier vidé,
  statut EN_ATTENTE_PAIEMENT, confirmation idempotente (pas de double événement
  ni de référence écrasée), `peutAccederOriginal`.
- **`PaiementServicePspSimuleTest`** (24 tests) : cycle carte complet
  (INITIE→EN_ATTENTE avec ref/secret, échec PSP → ECHEC + 502), conversion
  MGA→USD (montant/devise d'origine conservés sur le paiement), vérifications
  et anomalies, PayPal, réconciliation, expiration, remboursement.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `6557cf3` | `52728583671` | ❌ compilation | `PaypalRes.transactionId` est un **Long** : conversion `String.valueOf(...)` pour la nouvelle colonne `ref_transaction`. |
| `eb7c2f8` | `52728961872` | ❌ 7 échecs | (a) `any()` sur un paramètre **primitif** `long` → NPE d'unboxing qui corrompt l'état des matchers (erreurs `InvalidUseOfMatchers`/`UnfinishedVerification` en cascade sur les tests suivants) → `anyLong()` ; (2) le fixture du paiement converti doit porter les montants fixés au builder par `preparer()` (montantCommande/deviseCommande) ; (3) `9L` stocké → `"9"`. |
| `76b7285` | `52729439114` | ✅ **140 tests, 0 échec** | — |

## 4. Impact sur le contrat front

- **Aucune rupture** : erreurs toujours `{"message"}`, pagination et DTO
  inchangés ; `POST /api/commandes` renvoie toujours la `Commande`.
- Comportements nouveaux visibles côté SPA :
  - un panier dont une ligne n'est plus vendable (tarif changé, licence
    désactivée, retrait de vente, consentement manquant) → **409** `{"message": …}`
    au lieu d'un 500 — le panier n'est pas vidé, l'acheteur peut corriger ;
  - le montant confirmé par le front peut différer du snapshot panier : la
    commande reflète le prix **revalidé** ;
  - initier un paiement sur une commande déjà payée/annulée → 409 (inchangé) ;
  - une capture PayPal dont le montant capturé ne correspond pas → paiement
    ANOMALIE, la commande reste EN_ATTENTE_PAIEMENT (aucun accès téléchargement).

## 5. Non résolu et actions manuelles à ma charge

- [À CONFIRMER] Le rapprochement PayPal suppose que `GET /transaction/{id}` du
  PSP accepte le `transaction_id` renvoyé par `POST /paypal/creer-commande`
  (champ documenté dans `PaypalRes`). À valider contre le bac à sable PRIPEO
  (aucun accès réseau production autorisé).
- [À CONFIRMER] La colonne `paiement.ref_transaction` : en `ddl-auto=update`
  (défaut) elle est ajoutée automatiquement ; si la prod gère son schéma à la
  main, prévoir l'`ALTER TABLE paiement ADD COLUMN ref_transaction varchar(255)`
  (lot suivant : Flyway).
- Les paiements PayPal créés **avant** ce déploiement n'ont pas de
  `ref_transaction` → rapprochement serveur impossible pour eux (chemin
  historique conservé, documenté par un test).
- Le prix revalidé peut être supérieur au prix affiché au moment de l'ajout :
  le front devrait rafraîchir les prix du panier (affichage d'un avertissement)
  — enhancement front hors périmètre back.

## 6. Lot suivant — LOT_2 « fiabilité et optimisation » (fin du lot)

Tâches ordonnées (reprise des items 4→7) :

1. **Verrouillage et transaction du MediaWorker** : vérifier `MediaWorker`
   (batch `app.worker.batch-size`, delay 15 s) — verrou (`SKIP LOCKED` ou
   statut intermédiaire EN_TRAITEMENT posé atomiquement) pour éviter le double
   traitement par deux instances, transaction autour des étapes, reprise après
   échec. *Critère : un test qui verrouille « un média déjà EN_TRAITEMENT n'est
   pas repris par un second worker ».*
2. **Suppression d'acteur** : refuser la suppression du **dernier admin-sys** ;
   protéger une **Personne partagée** (rattachée à un bénéficiaire) lors d'une
   suppression d'acteur. *Critère : tests 409/400 pour ces deux cas.*
3. **Flyway** : dépendance + baseline (`baselineVersion` = état courant),
   migrations `V1__baseline.sql` (structure existante), migration
   `V2__paiement_ref_transaction.sql` si la table existe déjà ;
   `ddl-auto=validate` en production (`DDL_AUTO` défaut → validate ? à décider :
   garder update en dev via variable). *Critère : le contexte démarre avec
   Flyway actif et `ddl-auto=validate` dans les tests d'intégration si
   infrastructure disponible.*
4. **N+1, pagination bornée, index justifiés** : audit des listes
   (`mesCommandes` initialise les lignes N+1, panier `toDto` déjà batché),
   bornes de pagination (`size ≤ 100` comme notifications/média ?), index sur
   `paiement(statut, fournisseur, cree_le)` (rapprochement), `commande(id_acteur,
   statut)` (déjà présent), mesures avant/après via logs Hibernate SQL
   (`logging.level.org.hibernate.SQL`) — documenter dans `LOT_2.md`.

**Critères de validation** : CI verte après chaque sous-partie (commit cité) ;
un test par règle ; contrat front inchangé ; mesures N+1 avant/après notées ;
aucun secret dans les fichiers de suivi.
