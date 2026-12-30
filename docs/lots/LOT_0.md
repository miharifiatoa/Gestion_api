# LOT 0 — Contrôle de la phase 1 (sécurité)

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `9a8c3d3` (fin phase 1, CI verte run `52720095026`, 61 tests)
- **Périmètre** : vérifier par le code ET un test les 11 points de contrôle de la
  phase 1, corriger ce qui manque, sans casser le contrat front
  (erreurs `{message}`, pagination `content/totalElements/totalPages`, DTO existants).

## 2. Ce qui a été corrigé

### 2.1 Marquage de notification réservé au destinataire (IDOR) — ❌→✅
- **Problème** : `PATCH /api/notifications/{id}/lue` marquait n'importe quelle
  notification lue : `marquerLue(id)` ne recevait pas l'identité de l'appelant.
- **Correction** : `NotificationService.marquerLue(Long id, Long idActeur)` —
  refuse (AccessDeniedException → 403) si l'appelant n'est ni le destinataire
  (`idDestinataire` / `idActeurDestinataireUnique`), ni autorisé par l'audience
  (TOUS pour tous, ADMIN pour le staff). Le contrôleur passe `CurrentActeur.requireId()`.
- **Fichiers** : `NotificationService.java`, `NotificationController.java`
- **Test** : `NotificationServiceSecuriteTest` (refus hors destinataire, refus
  audience ADMIN par un client, acceptation destinataire / audience TOUS, inexistante = no-op).

### 2.2 Audience ADMIN invisible aux clients — ❌→✅
- **Problème** : la requête `inbox` incluait `audience = ADMIN` sans condition :
  tout client voyait les notifications de modération (titre, lien interne, etc.).
- **Correction** : paramètre `voirAdmin` (booléen, = `Roles.isStaff()`) dans
  `NotificationRepository.inbox` et `countNonLues` ; le service le passe pour
  inbox, count, parType et marquerToutesLues.
- **Fichiers** : `NotificationRepository.java`, `NotificationService.java`
- **Test** : `NotificationServiceSecuriteTest` (client → `voirAdmin=false`, staff → `true`).

### 2.3 Accès client à son propre acces/effectif rétabli — ❌→✅
- **Problème** : `GET /api/acteurs/*/acces/**` exigeait `ACTEUR_READ|ALL` à la
  couche HTTP et était **masqué** par la règle générique `GET /api/acteurs/**`
  (STAFF_ONLY) évaluée avant : un client recevait 403 sans jamais atteindre le
  `@PreAuthorize("… or @accesGuard.isSelf(#idActeur)")`.
- **Correction** : règles spécifiques `/api/acteurs/{id}/acces` et
  `/api/acteurs/{id}/acces/**` posées AVANT la règle générique — GET =
  `authenticated()` (le `@PreAuthorize` décide : self ou ACTEUR_READ), écritures
  = ACTEUR_WRITE|ALL. Doubles motifs (chemin exact + `/**`) pour couvrir les
  deux implémentations de matchers Spring Security 6.
- **Fichiers** : `SecurityConfig.java`, `SecurityWebTest.java` (import de `AccesGuard`
  pour l'évaluation SpEL en `@WebMvcTest`)
- **Test** : `ActeurAccesClientSelfTest` (self 200, autre 403, staff ACTEUR_READ 200,
  écriture client 403, anonyme 401).

### 2.4 confirmUpload refusé à tout autre que l'auteur ou la modération — ❌→✅
- **Problème** : `POST /api/media/{id}/confirm` n'appliquait aucun ownership :
  tout staff MEDIA_DEPOSER/MEDIA_WRITE pouvait confirmer le média d'un autre.
- **Correction** : le contrôleur charge le média (404 si absent/supprimé) et
  exige `idAuteur == appelant` ou une autorité de modération (`ADMIN_AUTHORITIES`,
  symétrique de `MediaEditService.modifier`). Sinon 403.
- **Fichier** : `MediaController.java`
- **Test** : `MediaPerimetreSecurityTest` (auteur 204, modérateur 204, contributeur
  d'autrui 403 sans appel service, introuvable 404, type interdit 403).

### 2.5 Taille d'upload plafonnée (déclarée ET réelle) — ❌→✅
- **Problème** : `app.upload.max-size-mb=50` n'était utilisé nulle part. L'upload
  part en PUT présigné direct vers MinIO : la limite multipart du servlet ne
  s'applique jamais, et la taille déclarée au prepare peut mentir.
- **Correction** : `MediaService` reçoit `app.upload.max-size-mb` (défaut 50) ;
  `prepareUpload` refuse (`IllegalArgumentException` → 400) une taille déclarée
  hors plafond ; `confirmUpload` vérifie la taille **réelle** (`stat.size()`) :
  dépassement → binaire supprimé de MinIO, média REJETE, notification, SecurityException → 403.
- **Fichiers** : `MediaService.java`, `MediaController.java` (prepare → 400 {message})
- **Test** : `MediaServiceConfirmUploadTest` (plafond 1 Mo en test : 2 Mo refusés
  aux deux étages, `traitementRepo` jamais sauvé).

### 2.6 Anciens jetons de reset invalidés — ❌→✅
- **Problème** : une nouvelle demande de reset laissait les liens précédents
  valables 1 h ; après un reset réussi, tout autre lien non utilisé restait utilisable.
- **Correction** : `PasswordResetTokenRepository.invaliderTousNonUtilises(idActeur)`
  (`@Modifying` UPDATE `used=true`) — appelé à chaque `forgot-password` acceptée
  (avant création du nouveau token) et après un `reset-password` réussi.
  Méthodes passées en `@Transactional`.
- **Fichiers** : `PasswordResetTokenRepository.java`, `AuthController.java`
- **Test** : `RegisterResetSecurityTest` (ordre invalider→créer via `InOrder`,
  reset invalide tous les jetons de l'acteur, token déjà utilisé → 400).

### 2.7 Profil par défaut sans secrets (défaut DB_PASSWORD supprimé) — ⚠️→✅
- **Problème** : `spring.datasource.password=${DB_PASSWORD:postgres}` — un mot de
  passe de démonstration s'appliquait silencieusement si la variable était absente.
- **Correction** : défaut supprimé (`${DB_PASSWORD}` obligatoire). JWT/OTP étaient
  déjà sans défaut et `SecretStartupValidator` refuse le démarrage sans secrets.
- **Fichiers** : `application.properties`
- **Test** : `ConfigSecretsTest` — toute propriété « sensible » (secret/password/
  access-key/api-key/token) doit être un placeholder `${VAR}` ou `${VAR:}` sans
  valeur littérale ; le profil actif par défaut ne doit pas être `local`.

### 2.8 Points vérifiés conformes sans modification de code
- **Recherche publique limitée à PRET** : `SearchController.searchMedias` force
  `statut=PRET` + ignore le paramètre statut pour les non-staff
  (`SearchSpecs.pretOnly()`), DTO stripé (`publicView=true`).
  **Test** : `SearchSpecsPretOnlyTest` (critères JPA : statut PRET, supprimeLe null)
  + `SearchMediasSecurityTest` préexistant.
- **Bootstrap admin/admin protégé** : secret d'environnement obligatoire via
  `X-Bootstrap-Secret`, comparaison à temps constant. **Test** : `BootstrapAdminSecurityTest`.
- **Limitation des connexions** : 3 échecs → 423, succès → compteur remis à zéro.
  **Test** : `LoginAttemptSecurityTest` (service réel en mémoire).
- **Actuator restreint** : starter non présent dans le `pom.xml` (aucun endpoint
  exposé) et le fallback `anyRequest().access(STAFF_ONLY)` refuse les anonymes
  comme les clients si l'actuator était ajouté un jour. **Test** : `ActuatorRestreintTest`
  (`/actuator/health`, `/actuator/env` → 401 anonyme, 403 client).

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `78c26f3` | `52725157194` | ❌ compilation | `generateToken(...)` attend `Set<String>` (pas `Set<Permission>`) ; `MEDIA_PUBLIER` n'existe pas dans l'enum `Permission` → vérifier signatures et enums avant d'écrire les tests. |
| `7f3b6e8` | `52725522577` | ❌ 1 erreur | `InvalidUseOfMatchers` : `verify(...).equal(x, eq(y))` mélange valeur brute et matcher → `verify()` prend des valeurs pures ou uniquement des matchers. |
| `14b09d9` | `52725858848` | ✅ **92 tests, 0 échec** | — |

## 4. Impact sur le contrat front

- **Aucune rupture** : corps d'erreur toujours `{"message": ...}`, pagination et
  DTO inchangés ; `POST /api/media/uploads` renvoie toujours le même JSON (HTTP 200).
- Comportements nouveaux visibles côté SPA :
  - marquer une notification non destinée → **403** ;
  - confirmer l'upload d'un média non à soi → **403** (avant : 204) ;
  - préparer un upload trop volumineux → **400** `{"message":"Fichier trop volumineux…"}` ;
  - confirmer un fichier dont la taille réelle dépasse le plafond → **403** ;
  - un client peut de nouveau consulter SON périmètre
    (`GET /api/acteurs/{son-id}/acces`, `/role`, `/effectif` → 200) ;
  - une demande de reset invalide les liens précédents : seul le dernier email est valable.

## 5. Non résolu et actions manuelles à ma charge

- **Ops** : `DB_PASSWORD` (et `JWT_SECRET`, `OTP_SECRET`, `MINIO_ACCESS_KEY`,
  `MINIO_SECRET_KEY`) doivent être fournis par l'environnement — le déploiement
  sans ces variables ne démarre plus (volontaire, mais à prévoir côté ops).
- [À CONFIRMER] Le test `confirmUpload` simule MinIO (mock) et une Tika réelle sur
  des octets JPEG/ZIP ; le chemin antivirus/ClamAV du pipeline complet n'est pas
  exercé en CI (socket absent) — couverture du pipeline limitée à ce que font les
  mocks ; à confirmer sur un environnement d'intégration.
- [À CONFIRMER] Les comportements de production (MinIO réel, URLs présignées)
  restent à valider par un déploiement de recette.
- LOT_1 non commencé : attente de validation du propriétaire.

## 6. Lot suivant — LOT_1 « fiabilité et optimisation »

Tâches ordonnées (une partie seulement si trop gros, puis s'arrêter) :

1. **Tests du comportement actuel** : prix (MediaPriceResolver / Tarif),
   commande (montantTotal, lignes), paiement avec PSP simulé (Pripeo).
2. **Tarif revalidé à la commande** (vente, licence, consentement) — le prix
   stocké doit être re-vérifié côté serveur.
3. **Verrou à l'initiation du paiement** (idempotence + anti double-spending) et
   **rapprochement PayPal côté serveur** (montant/devise confirmés par l'API PayPal).
4. **Verrouillage et transaction du MediaWorker** (batch, reprise, pas de double
   traitement).
5. **Suppression d'acteur** : refuser le dernier admin ; protéger une `Personne`
   partagée (bénéficiaire rattaché).
6. **Flyway** avec baseline sur la base existante, `ddl-auto=validate` en production.
7. **N+1, pagination bornée, index justifiés** — avec mesures avant/après.

**Critères de validation** : CI verte après chaque sous-partie (commit cité) ;
un test par règle ajoutée ; contrat front inchangé ; mesures N+1 documentées
dans `LOT_1.md` ; aucun secret dans les fichiers de suivi.
