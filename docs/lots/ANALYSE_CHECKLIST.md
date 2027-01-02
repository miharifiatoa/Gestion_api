# Analyse du repo — Checklist « Mises à jour backend » (AUDIT_FULLSTACK × PHASE_1 §7)

> Analyse réalisée le **02/01/2027** en suivant la checklist fournie, item par
> item, **dans le code et les tests actuels** (pas seulement dans les rapports
> de lots antérieurs). Règle de la checklist appliquée : `- [x]` = test associé
> vert **et** build CI vert ; sinon l'item reste ouvert, partiel ou [À CONFIRMER].
> Aucun code applicatif modifié par cette analyse ; aucun endpoint créé
> (la checklist impose `ENDPOINTS.md` **validé avant code** pour la Phase 3 —
> l'inventaire draft est au § 5, en attente de validation).

- **Snapshot analysé** : branche `arena/7a6b9fc4-gestion-api` @ `8d68eff`
  (= `main` `e191115`, merge PR #1 lots 0→6, + PR #2 LOT 7 ouverte, non fusionnée)
- **État du code** : 226 fichiers Java main + 36 fichiers de test, **200 tests CI verts**
  (run `53271129342`, 0 échec, 0 ignoré), PostgreSQL/Redis réels en CI.
- **Front** : aucun dépôt front dans cet environnement → tout ce qui exige de
  vérifier un écran front est marqué [À CONFIRMER] (côté back vérifiable sinon).

## 0. Verdict global

La checklist est datée du 29/12/2026 sur le commit `38c3058` (« 0 test, aucune
correction appliquée »). Depuis, les **lots 0→2 (fusionnés via PR #1)** ont
traité l'essentiel des Phases 1 et 2, et les lots 3→7 (CI réelle, seeds, quota,
i18n, gardes) ont verrouillé le socle. La checklist est donc **en grande partie
périmée sur ses prémisses** (§ 1), mais il reste des résidus concrets,
surtout en Phase 3.

| Phase | ✅ fait (test+CI) | 🟡 partiel | ❌ restant | [À CONFIRMER] |
|---|---|---|---|---|
| 0 — Déblocage CI | ✅ | — | — | rotation secrets (propriétaire) |
| 1 — Sécurité (F-01,02,06,07,08,10,11,12,13,14,20,25,27) | 6 | 7 | 0 (`*-` résidus) | décisions produit (GPS, statuts) |
| 2 — Robustesse/perf (F-05,15,16,17,18,19,22,23,24,28) | 2 | 8 | 0 (`*-` résidus) | front F-05/F-28, PSP, recette |
| 3 — Endpoints (F-03,04,09,21) | 0 | F-04 (back ✅) | F-03, F-09, F-21 | usages front réels |
| 4 — Plateforme/front (F-17 CI, 26, 29) | CI gatée | scan CVE/README | F-26, F-29, plan front | CVE Boot 3.3.0 |

## 1. Prémisses de la checklist devenues fausses ou trompeuses

| Prémisse (29/12/2026) | Réalité au 02/01/2027 |
|---|---|
| « 0 test », CI bloquée (jeton 403), branche `f0c707e` jamais poussée | 200 tests, CI verte à chaque push, PR #1 fusionnée, PR #2 ouverte. Le bundle `f0c707e` n'a jamais été intégré tel quel : les corrections ont été réécrites lot par lot (LOT_0→LOT_7). |
| « base jetable **Testcontainers** » (règle en-tête) | Testcontainers **abandonné** (LOT_3 § 2.4 : probe Docker JVM incompatible avec le runner) au profit des **services GHA natifs** PostgreSQL/Redis — même esprit ( bases jetables, jamais la prod), outil différent. Écart à assumer dans `CONTRAT.md`/README. |
| `application-local.properties` présent dans le dépôt | Fichier **retiré** de HEAD (il existe encore dans l'historique au commit `38c3058`) et gitignoré ; `ConfigSecretsTest` verrouille les placeholders. → **rotation des secrets historiquement exposés toujours due** par le propriétaire [À CONFIRMER], hors code. |
| Phase 0 « premiers tests rouges F-01→F-27 » | Les noms de classes de la checklist (`SearchPublicTest`, `AuthSecurityTest`, `ErrorCodesTest`…) n'existent pas tels quels : l'équivalent réel est la suite des lots 0→2 (`SearchMediasSecurityTest`, `BootstrapAdminSecurityTest`, `GlobalExceptionHandlerTest`…). Les tests **existent**, sous d'autres noms. |

## 2. Phase 1 — Sécurité : 6 ✅, 7 🟡 (résidus ciblés, aucun trou béant)

| Item | Verdict | Preuve (code · test · lot) | Résidu |
|---|---|---|---|
| **F-01** Profil/secrets | ✅ | `spring.profiles.active=${SPRING_PROFILES_ACTIVE:}`, aucun défaut littéral de secret (`application.properties`), `SecretStartupValidator`, swagger fermé par défaut (`app.swagger.public:false`), local gitignoré · `ConfigSecretsTest` · LOT_0/3 | Rotation propriétaire des secrets de l'ancien fichier local [À CONFIRMER]. |
| **F-02** Recherche publique | ✅* | `SearchController.searchMedias` force `PRET` + `supprimeLe=null` (`SearchSpecs.pretOnly`) et ignore `statut` pour non-staff ; `MediaDto.from(publicView)` stripe GPS/OCR/`cleObjet`/mineur/consentement · `SearchSpecsPretOnlyTest`, `MediaDtoStripTest`, `SearchMediasSecurityTest` · préexistant + LOT_0 | *Décision produit **GPS des `PRET` public ?** non consignée : comportement actuel = stripé pour non-staff. À trancher et écrire dans `CONTRAT.md` (absent, § 6). |
| **F-06** Bootstrap | 🟡 | `POST /init` **et** login `admin/admin` de secours protégés par secret d'env (`X-Bootstrap-Secret`, comparaison constante), refus 403 · `BootstrapAdminSecurityTest` | Le raccourci `admin/admin` dans `/login` **n'est pas retiré** (gardé par le secret) ; `GET /api/auth/status` reste en `permitAll` anonyme (`SecurityConfig`) — la checklist voulait les deux fermés. Décision à prendre. |
| **F-08** Anti-brute-force | 🟡 | `LoginAttemptService` branché dans `AuthController.login`, verrouillage après N échecs (défaut 5) · `LoginAttemptSecurityTest` | Clé = **compte seul** (pas d'IP) ; échecs seulement en `log.debug` (pas de `LOGIN_ECHEC` audité) ; statut **423** « Locked », pas le 429 de la checklist ; flux **OTP sans aucun test** (`OtpController` non couvert). |
| **F-07** JWT révocable | 🟡 | `JwtAuthenticationFilter` **recharge l'acteur en base à chaque requête** : `actif=false` refusé, autorités reconstruites du rôle courant → désactivation/rôle retiré effectifs immédiatement · `JwtAuthenticationFilterTest` · préexistant vérifié LOT_0 | Pas de `tokenVersion` : un **changement de mot de passe n'invalide pas** les anciens jetons (validité toujours 86400 s par défaut). |
| **F-10** Erreurs HTTP | 🟡 | Handler dédié `ResponseStatusException` (statut+raison) LOT_4 ; catch-all générique sans message interne ; **zéro `printStackTrace`** ; `AccessDeniedException→403` | `IllegalArgumentException/IllegalStateException` métier → **500 générique** hors cas locaux (certains contrôleurs mappent 400/409) — dette déjà notée LOT_6 §5. `DebugAdvice` n'a pas été supprimé : il est **sanitisé** (message stable loggué serveur) mais répond en **texte brut**, pas en `{message}`. Panier vide → 409 ✅ testé (`CommandeControllerRefusTest`). |
| **F-11** Notifications | ✅ | `marquerLue(id, idActeur)` contrôle destinataire/audience au service ; inbox/compteurs `voirAdmin` staff-only · `NotificationServiceSecuriteTest` · LOT_0 | Écart de contrat mineur : autrui → **403** (implémentation), la checklist attendait 404 anti-énumération. À consigner. |
| **F-12** Périmètre | 🟡 | `ActiviteController` gardé sur POST/PUT/GET/DELETE (`requireActivite`) ; `PersonneController` filtre les bénéficiaires hors périmètre · `ActivitePerimetreSecurityTest`, `PersonnePerimetreSecurityTest` · LOT_0 | **CIN/téléphone non masqués** : `PersonneController` sérialise encore l'**entité** `Personne` (et `ActeurDto.PersonneDto` expose `cin`/`telephone`) à qui passe le périmètre — pas de DTO à masquage par profil. |
| **F-13** Matchers URL | ✅ 🟡 | Règles self `/api/acteurs/*/acces/**` **avant** le générique `STAFF_ONLY` (`SecurityConfig`) ; `GET /api/paiements` accepte `COMMANDE_READ` ; tarifs en `TARIF_READ` (`@PreAuthorize`) · `ActeurAccesClientSelfTest` · LOT_0 | — |
| **F-14** `confirmUpload` | 🟡 | Contrôle auteur/modération au contrôleur, 404 si absent/supprimé · `MediaPerimetreSecurityTest`, `MediaServiceConfirmUploadTest` · LOT_0 | **Pas de garde de transition** : re-confirmer un média `PRET` (ou déjà `EN_ATTENTE_VALIDATION`) repasse le statut et re-notifie — le `409` attendu par la checklist n'existe pas. |
| **F-25** Reset password | ✅ | Anciens jetons invalidés à chaque nouvelle demande **et** après reset réussi ; plafond 3 demandes/h/compte (silencieux, anti-énumération) ; 32 o `SecureRandom`, SHA-256 stocké, 1 h, usage unique conservés · `RegisterResetSecurityTest` · LOT_0/1 | Limite par compte, pas par IP (même remarque que F-08). |
| **F-20** Upload plafonné | 🟡 | Plafond déclaré à `prepareUpload` **et** taille réelle MinIO vérifiée à `confirmUpload` (suppression + `REJETE` si dépassement) · `MediaServiceConfirmUploadTest` · LOT_0 | Nettoyage des dépôts `EN_ATTENTE` non confirmés : `MediaOrphanCleaner` supprime les objets MinIO **sans ligne en base** (hebdo) mais les lignes `EN_ATTENTE` sans objet sont seulement **logguées**, jamais purgées. |
| **F-27** Actuator | ✅ (autrement) | Le starter actuator est **absent du pom** (rien à exposer) ; fallback `anyRequest` STAFF_ONLY si ajouté un jour · `ActuatorRestreintTest` · LOT_0 | La checklist supposait `health,info,metrics` exposés aux staffs : ici même `health` n'est pas servi. Durcissement sup. à consigner dans `CONTRAT.md`. |

**Clôture Phase 1 (checklist)** : CI verte ✅ (200 tests) ; `PHASE_1.md` ❌ absent
(équivalent dispersé dans `docs/lots/LOT_0.md`→`LOT_7.md`) ; `CONTRAT.md` ❌ absent ;
liste de rotations propriétaire [À CONFIRMER].

## 3. Phase 2 — Robustesse/perf : socle livré, 8 résidus 🟡

| Item | Verdict | Preuve | Résidu |
|---|---|---|---|
| **F-15** Prix revalidés | ✅ | `CommandeService.passer` recalcule via `TarifService` (vente/licence/consentement), ligne invalide → refus · `CommandeServicePassageTest`, `TarifServicePrixTest` · LOT_1 | — |
| **F-18** Worker claim | ✅ | Réservation transactionnelle (`TransactionTemplate`), `RUNNING`+`demarreLe` persistés avant travail, reprise des bloqués > 30 min · `MediaWorkerVerrouTest` · LOT_2/3 | — |
| **F-05** DTO commande | 🟡 | `CommandeDto` **existe et aligné** (`montantTotal`, `lignes[].prixUnitaire`, `lignes[].quantite`) — mais **jamais utilisé** : `POST/GET /api/commandes` sérialisent toujours l'entité (`total`, `prixApplique`, pas de `quantite`) | Brancher le DTO = changement de contrat front → validation des écrans (`CartPage`, `CheckoutPage`, `CommandesTab`, `PaymentStatus`) requise ; front absent d'ici [À CONFIRMER]. Décision dans `CONTRAT.md`. |
| **F-16** Flyway | 🟡 | Flyway baseline + scripts `V…__…`, `ddl-auto=validate` par défaut, validés sur PG réel · `FlywayConfigTest`, `PostgresSchemaIntegrationTest` · LOT_2/3 | Schéma complet **par migrations uniquement** sur base neuve : non (Hibernate `update` crée encore le schéma ; le test A assume `update`). Migrations appliquées à la main en prod (question §8.7) : [À CONFIRMER] ops (cf. LOT_7 §5). |
| **F-19** Paiement PSP | 🟡 | `findForUpdate` dans `preparer` (anti-doublon d'initiation, clé d'idempotence testée) ; **rapprochement PayPal serveur** montant/devise/référence (`ANOMALIE` si écart) ; cron de réconciliation verrouillé · `PaiementServicePspSimuleTest` · LOT_1 | Pas de webhook signé : le choix « rapprochement par cron » n'est **consigné nulle part** ; validation bac à sable PSP toujours due (LOT_7 P1/P2 🔴). |
| **F-22** N+1 / recherche | 🟡 | `mesCommandes` 1 requête join-fetch **verrouillée par comptage SQL réel** petit/grand volume (LOT_7) ; `/api/search/*` plafonné `size≤50` · `PageablesTest` | `generate_statistics` non activé ; **index trigramme absent** (`LIKE %…%` non indexé — justification par mesure recette manquante) ; comparatif temps de réponse avant/après : bench recette non exécuté (LOT_7 H2/H3). |
| **F-24** Suppression acteur | 🟡 | Refus dernier admin-sys (409) ; Personne partagée **détachée/conservée** · `ActeurSuppressionProtectionTest` · LOT_2 | **Auto-suppression non refusée** (aucun contrôle soi-même) ; cascade `ALL` sur `Acteur.personne` toujours dans l'entité (contournée par le service). |
| **F-17** Socle tests | 🟡 | Commerce/prix/commande/paiement simulé/search/sécurité couverts (31 classes de test) | **OTP : zéro test** (`OtpController`/`OtpService` non exercés) ; pas de test panier isolé (couvert via passage de commande). |
| **F-23** Audit unique | 🟡 | IP/UA jamais exposés hors `AUDIT_READ` (les deux routes d'audit sont gardées) | **Deux chemins toujours actifs** (`AuditService` manuel + `AuditTrailService`/listener/aspect) ; dépendance **`hibernate-envers` morte** (aucun `@Audited`) ; double route `/api/audit` vs `/api/journal-audit` (= F-21). |
| **F-28** Taux de change | 🟡 | Back = source unique des montants débités : `DeviseService` synchro Frankfurter planifiée, `convertir` côté paiement | Décision « Frankfurter = affichage front seul » non consignée ; usage front réel [À CONFIRMER]. |
| Transverse DTO | 🟡 | Plusieurs DTO dédiés existent (`ActeurDto`, `MediaDto`, `PanierDto`…) | Entités encore sérialisées : `Commande`, `Personne`, `JournalAudit`, `Licence` (dont `GET /api/licences` public). |

## 4. Phase 3 — Endpoints : le gros du restant (inventaire draft § 5)

Prérequis `ENDPOINTS.md` **validé avant code** : ❌ absent à ce jour — le § 5
ci-dessous en est l'inventaire **back seul** (160 routes, 29 contrôleurs),
à valider contre les usages front réels avant d'écrire le moindre endpoint.

| Item | Verdict | Constat code |
|---|---|---|
| **F-03** `GET /api/commandes/{id}` | ❌ **absent** | Seuls `POST /api/commandes`, `GET /api/commandes` (liste), `POST /{id}/paiement` existent. Le service n'a pas de lecture scopée par propriétaire. Parcours retour paiement front : [À CONFIRMER]. |
| **F-09** `POST /api/notifications` | ❌ endpoint absent | `NotificationService.creer(Notification)` **public** existe (utilisé en interne) ; aucun POST exposé (seuls GET inbox/count + PATCH lus). |
| **F-09** `PATCH /api/acteurs/{id}/actif` | ❌ absent | Aucune route dédiée ; seul `PUT /api/acteurs/{id}` (entité complète, `ACTEUR_WRITE`) peut positionner `actif`. |
| **F-09** `GET /api/media/{id}/series` | ❌ route propre absente | Seule la route **doublée** `/api/media-series/api/media/{idMedia}/series` existe ; `MediaSerieService.itemsOfMedia` est prêt. |
| **F-09** `POST /api/activites/{id}/groupements` | ❌ absent | Relation M2M `Activite.groupements` ↔ `Groupement.activites` présente ; seul `POST /localisations/{id}/groupements` (création) existe. |
| **F-09** `GET /api/acteurs/acces/cibles/{type}/{id}/acteurs` | ❌ absent | Aucune route ni requête « acteurs par cible » dans `ActeurAccesRepository` (on sait lister les cibles d'un acteur, pas l'inverse). Créer ou retirer l'appel front : décision. |
| **F-21** Route reprise doublée | ❌ présente | `POST /api/acteurs/api/admin/reprise/apercu` (`ActeurController`, classe `/api/acteurs` + méthode `/api/admin/…`). |
| **F-21** Double login legacy | ❌ présent | `POST /api/acteurs/login` toujours là : renvoie un `ActeurDto` (CIN/tél inclus, **sans JWT**), **contourne `LoginAttemptService`** ; de fait borné par la règle URL `ACTEUR_WRITE` (injoignable anonymement), mais surface morte à trancher/supprimer. |
| **F-21** Double audit | ❌ présent | `GET /api/audit` (dans `CommandeController`, page brute) **et** `GET /api/journal-audit` (+ `/entite/{entite}/{id}`), tous deux `AUDIT_READ`, payloads différents. |
| **F-21** Endpoints sans appelant connu | ❔ à trancher | Présents : `/api/mon-espace/*`, `GET /api/search/valeurs`, `/api/devises/*`, `EntiteMediaController` (3 routes), classification de série (`/api/media-series/{id}/classification`). Gardé/déprécié/supprimé : **non documenté** (appelants front [À CONFIRMER]). |
| **F-04** Téléchargement acheté | ✅ back / ❔ front | Back strict et complet : achat requis (403), quota 429 (`TelechargementController`) testés. Câblage UI : hors repo, proposition Phase 4. |

## 5. Inventaire endpoints (draft `ENDPOINTS.md` — validation requise avant code)

Surface actuelle (back) : **160 méthodes de routes, 29 contrôleurs**, dont le
commerce (`panier`, `commandes`, `paiements`, `telechargements`, `licences`,
tarifs), le référentiel terrain (programmes→activités→groupements→bénéficiaires,
localisations, attributs/valeurs), les médias (upload/confirm/valider,
séries, taxons, classifications), l'auth/acteurs/périmètres et l'audit.

**À créer** (service prêt ou non) : `GET /api/commandes/{id}` (F-03, service scopé à écrire) ·
`POST /api/notifications` (service prêt) · `PATCH /api/acteurs/{id}/actif` (service à écrire) ·
`GET /api/media/{id}/series` (service prêt, route à corriger) ·
`POST /api/activites/{id}/groupements` (relation prête, service à écrire) ·
`GET /api/acteurs/acces/cibles/{type}/{id}/acteurs` (requête + service à écrire, ou retrait front).

**À nettoyer/trancher** (supprimer, déprécier avec alias temporaire, ou garder en le documentant) :
route reprise doublée · route série doublée · `POST /api/acteurs/login` legacy ·
doublon `/api/audit` · `/mon-espace/*`, `/api/search/valeurs`, `/api/devises/*`,
`EntiteMediaController`, classification série (appelants front à confirmer).

Pour chaque nouvel endpoint, grille de la checklist à appliquer : DTO dédié,
permission **et** propriété/périmètre au service, 404 anti-énumération,
pagination bornée, OpenAPI aligné, jamais d'écriture audit/paiement ni de
secret sérialisé.

## 6. Phase 4 — Plateforme & front

- **CI** 🟡 : `mvn -B verify` gaté sur push/PR avec PG/Redis réels ✅ ;
  **aucun scan de vulnérabilités** (ni OWASP dependency-check, ni Trivy/CodeQL) ;
  Spring Boot **3.3.0** toujours en place — CVE éventuelles [À CONFIRMER] faute de scan.
- **README back** ❌ absent (démarrage, variables requises, profil prod,
  procédure d'init, commandes de test — à écrire, contenu déjà dispersé dans
  `application.properties` commenté + les LOTs).
- **Config prod réelle** [À CONFIRMER] ops (profil explicite, `minio.url`
  public/interne, CORS, nombre d'instances) — voir LOT_7 §5, inchangé par cette analyse.
- **F-29** (front : 404 avalés en silence) et **F-26** (front : `me()` + listener
  logout) : ❌ côté front, **hors repo** — proposition + accord requis, rien à
  coder ici sans accès au front.
- **Proposition de plan front** (document) : ❌ absente ; amorce = F-04 câblage
  téléchargement, F-05 DTO commande, F-03 retour paiement, F-26/F-29 session
  (cf. § 7, étape 5).

**Règles transverses de la checklist** : un commit par correction ✅ (pratique
des lots) · branche dédiée, pas de merge sans validation ✅ · aucun secret en
dépôt ✅ (`ConfigSecretsTest`, `.gitignore`) · jamais prod/local pour les tests ✅
(services CI jetables ; écart Testcontainers documenté § 1) · **`CONTRAT.md` ❌
absent** — c'est la dette documentaire principale (statuts 423/403 divergents,
cap search 50, DTO commande en attente, GPS stripé, actuator absent…) ·
front non modifié ✅.

## 7. Ordre recommandé (prochaines étapes, validations requises)

1. **Valider cette analyse** puis créer `CONTRAT.md` consignant les divergences
   déjà en place (423 login, 403 notification d'autrui, cap search 50, GPS
   stripé, actuator absent, contrat `{message}`/i18n) et les décisions produit
   en attente (F-02 GPS, F-06 raccourci admin/admin + statut anonyme, webhook
   vs rapprochement F-19). Sans `CONTRAT.md`, chaque correction rouvre le débat.
2. **Résidus Phase 1** (un commit + un test chacun) : F-14 garde de transition
   `confirmUpload` (409) → F-12 DTO `Personne` masqué → F-07 invalidation des
   jetons au changement de mot de passe → F-08 IP + audit `LOGIN_ECHEC` + tests
   OTP → F-10 mapping global IAE/ISE→4xx → F-20 purge des `EN_ATTENTE` →
   tranche F-06 (retrait du raccourci et/ou statut protégé).
3. **Résidus Phase 2** : F-24 refus d'auto-suppression → F-23 chemin d'audit
   unique + retrait Envers + route d'audit unique → F-05 branchement
   `CommandeDto` (après validation front des 4 écrans) → F-22 mesure recette
   puis index trigramme si justifié → F-16 schéma par migrations seules (chantier).
4. **Phase 3** : faire valider le § 5 (draft `ENDPOINTS.md`) par le propriétaire
   **et** le front (usages réels), puis dans l'ordre : F-03 (`GET /commandes/{id}`,
   valeur métier) → F-09 un endpoint à la fois → F-21 nettoyages (avec alias
   dépréciés le temps de la bascule front si besoin).
5. **Phase 4** : scan de dépendances en CI + évaluation Boot 3.3.0 → `README.md`
   back → proposition de plan front (F-04/F-26/F-29) **avec accord avant code**.
6. En parallèle, les 🔴 hors code déjà classés au LOT_7 §5 restent dus :
   rotation des secrets (propriétaire), contrôles de base cible (ops),
   recette MinIO/ClamAV + benchmark (recette), bac à sable PSP (PSP).

*Tant que les étapes 1–2 de validation ci-dessus ne sont pas franchies, aucun
endpoint de la Phase 3 ne doit être écrit — c'est la porte que la checklist
elle-même impose.*
