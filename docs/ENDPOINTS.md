# ENDPOINTS.md — inventaire des routes de l'API (DRAFT)

> **DRAFT Phase 4** — à valider par le propriétaire + le front avant tout
> retrait de route. Généré depuis le code réel (contrôleurs + `SecurityConfig`),
> pas depuis la mémoire. D4 (CONTRAT.md) : Phase 3 exécutée sur la liste de
> l'analyse §5 ; ce draft tranche les appelants inconnus restants [À CONFIRMER].

## 0. Conventions (contrat front, CONTRAT.md §2)

- **Auth** : `Authorization: Bearer <JWT>` ; le filtre recharge l'acteur en
  base à chaque requête (jetons révocables — claim `tv`) ; permissions
  effectives = celles du rôle en base, pas celles du jeton.
- **Erreurs** : corps unique `{"message": "…"}` i18n (FR par défaut,
  `Accept-Language: en` → EN). 400 IAE / 401 / 403 / 404 anti-énumération /
  409 ISE / 423 brute-force (compte **et** IP) / 429 quota téléchargement.
- **Pagination** : `?page=&size=` → `{content, totalElements, totalPages, …}` ;
  `/api/search/*` plafonné `size ≤ 50`.
- **Périmètre** : les routes "staff" portent un garde `scope.require*` (403
  hors périmètre) ; le filtrage de liste est appliqué côté service.
- **Idempotence** : `Idempotency-Key` requis sur l'initiation de paiement.
- **Accès** — abréviations : `public` (permitAll), `auth` (authentifié),
  `staff` (règle URL STAFF_ONLY : tout personnel), `perm: X` (@PreAuthorize ou
  règle URL avec autorité), `périmètre` (garde ScopeService).

## 1. Auth & OTP

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/auth/status` | public | anonyme conservé (D2) |
| POST | `/api/auth/init` | public | création premier admin-sys ; exige `app.bootstrap.secret` |
| POST | `/api/auth/login` | public | 423 après N échecs (compte + IP) ; audit LOGIN_ECHEC |
| POST | `/api/auth/register` | perm: ACTEUR_WRITE | |
| GET | `/api/auth/me` | auth | |
| POST | `/api/auth/forgot-password` | public | 3 demandes/h max |
| POST | `/api/auth/reset-password` | public | jeton à usage unique, invalidant |
| POST | `/api/auth/otp/demande` | public | |
| POST | `/api/auth/otp/verifier` | public | tentatives plafonnées |
| GET | `/api/acteurs/login` | — | **SUPPRIMÉ (LOT 8, D3)** — login legacy |

## 2. Acteurs, accès, rôles

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/acteurs` | staff (perm: ACTEUR_READ) | |
| GET | `/api/acteurs/{id}` | staff ou soi-même | |
| GET | `/api/acteurs/par-role/{idRole}` | staff (ACTEUR_READ) | |
| POST | `/api/acteurs` | perm: ACTEUR_WRITE | |
| PUT | `/api/acteurs/{id}` | perm: ACTEUR_WRITE | |
| PATCH | `/api/acteurs/{id}/actif` | perm: ACTEUR_WRITE | **F-09** ; 409 si dernier admin-sys actif |
| DELETE | `/api/acteurs/{id}` | perm: ACTEUR_WRITE | 409 dernier admin-sys ; **409 auto-suppression (F-24)** ; personne partagée conservée |
| GET | `/api/acteurs/{idActeur}/acces/effectif` | auth + self via @accesGuard | |
| GET | `/api/acteurs/{idActeur}/acces` | auth + self / écritures ACTEUR_WRITE | |
| GET | `/api/acteurs/{idActeur}/acces/role` | auth + self | |
| PUT | `/api/acteurs/{idActeur}/acces` | perm: ACTEUR_WRITE | |
| POST | `/api/acteurs/{idActeur}/acces` | perm: ACTEUR_WRITE | |
| DELETE | `/api/acteurs/{idActeur}/acces/{type}/{idCible}` | perm: ACTEUR_WRITE | |
| GET | `/api/acteurs/acces/cibles/{type}/{idCible}/acteurs` | perm: ACTEUR_READ | **F-09** ; 400 type inconnu → `{"acteurIds":[…]}` |
| GET | `/api/role-acteurs`, `/{id}`, `/code/{code}` | staff (GET) / ROLE_WRITE (écritures) | |

## 3. Notifications

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/notifications` | auth | inbox (destinataire direct + audience TOUS ; ADMIN staff only) |
| GET | `/api/notifications/count-non-lues` | auth | badge UI |
| POST | `/api/notifications` | perm: NOTIFICATION_WRITE | **F-09** ; 201. **Phase 4 : sans `idDestinataire`, `audience` OBLIGATOIRE (ADMIN\|TOUS) — plus de défaut TOUS** |
| PATCH | `/api/notifications/{id}/lue` | auth | 403 si pas le destinataire |
| PATCH | `/api/notifications/tout-lu` | auth | |

## 4. Boutique — panier, commandes, paiements

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/panier` | auth | |
| POST | `/api/panier/lignes` | auth | `quantite` figée à 1 (média numérique, doublon média+licence refusé) |
| DELETE | `/api/panier/lignes/{idLigne}` | auth | |
| DELETE | `/api/panier` | auth | vide le panier |
| POST | `/api/commandes` | auth | passage commande : revalidation tarifaire, `total = Σ prix × quantité` |
| GET | `/api/commandes` | auth | mes commandes (staff : élargi) |
| GET | `/api/commandes/{id}` | auth | **F-03** : owner ou staff COMMANDE_READ, sinon **404 anti-énumération** `{message}` |
| POST | `/api/commandes/{id}/paiement` | perm: PAIEMENT_WRITE | confirmation/rapprochement |
| GET | `/api/paiements/fournisseurs` | auth | |
| POST | `/api/commandes/{id}/paiements` | auth | initiation ; `Idempotency-Key` requis |
| POST | `/api/paiements/{id}/verifier` | auth | polling PSP |
| POST | `/api/paiements/{id}/capturer` | auth | |
| POST | `/api/paiements/{id}/rembourser` | perm: PAIEMENT_WRITE | |
| GET | `/api/paiements` | perm: PAIEMENT_WRITE ou COMMANDE_READ | |
| GET | `/api/telechargements/{idMedia}` | auth | achat requis (403), quota (429), URL signée courte |

**Contrat montants** (verrouillé par test `CommandeDtoContratTest`) :
`montantTotal = Σ (prixUnitaire × quantite)` ; `quantite = 1` par ligne ;
`montantTotal` = total stocké figé à la commande (pas de recalcul au rendu).

## 5. Médias

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| POST | `/api/media/uploads` | perm: MEDIA_DEPOSER/MEDIA_WRITE | préparation (présigné MinIO) |
| POST | `/api/media/{id}/confirm` | perm: MEDIA_DEPOSER/MEDIA_WRITE | pipeline lancé, statut EN_ATTENTE_VALIDATION |
| POST | `/api/media/{id}/valider` | perm: MEDIA_VALIDER/MEDIA_PUBLIER | |
| POST | `/api/media/{id}/rejeter` | perm: MEDIA_VALIDER/MEDIA_PUBLIER | |
| PATCH | `/api/media/{id}` | perm: MEDIA_DEPOSER/MEDIA_WRITE/MEDIA_PUBLIER | 409 re-confirm média (LOT 8) |
| PATCH | `/api/media/{id}/statut` | perm: MEDIA_PUBLIER | |
| GET | `/api/media/{id}` | staff | visibilité contrôlée |
| GET | `/api/media/mine` | perm: MEDIA_READ/MEDIA_WRITE | |
| GET | `/api/media/{id}/url` | public (GET) | URL signée courte |
| POST | `/api/media/{id}/liens` | perm: MEDIA_DEPOSER/MEDIA_WRITE | |
| GET | `/api/media/{id}/liens` | auth | |
| DELETE | `/api/media/{id}` | perm: MEDIA_SUPPRIMER/MEDIA_WRITE | |
| GET | `/api/programmes/{id}/medias` | staff | EntiteMediaController |
| GET | `/api/activites/{id}/medias` | staff | |
| GET | `/api/groupements/{id}/medias` | staff | |
| POST | `/api/admin/reprise/apercu` | perm: MEDIA_PUBLIER | **LOT 8** : aperçu de reprise des dépôts EN_ATTENTE expirés |

## 6. Séries, taxons, classifications

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/media-series`, `/{id}`, `/{id}/items` | perm: MEDIA_READ | |
| GET | `/api/media-series/media/{idMedia}/series` | perm: MEDIA_READ | **route corrigée LOT 8 (F-21)** — l'ancienne doublon `/api/media-series/api/media/…` est morte |
| POST | `/api/media-series` | perm: MEDIA_WRITE | |
| POST | `/api/media-series/from-media/{idMedia}` | perm: MEDIA_WRITE | |
| PUT/DELETE | `/api/media-series/{id}` | perm: MEDIA_WRITE | |
| POST/DELETE | `/api/media-series/{id}/items…` | perm: MEDIA_WRITE | |
| GET/PUT | `/api/media-series/{id}/classification` | MEDIA_READ / MEDIA_WRITE | |
| GET/POST/PUT/DELETE | `/api/media-taxons…` | MEDIA_READ / MEDIA_WRITE | |
| GET/PUT/DELETE | `/api/media/{idMedia}/classification`, `/api/media/classifications` | MEDIA_READ / MEDIA_WRITE | |

## 7. Tarifs, licences, devises

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/licences`, `/api/licences/{id}` | public | entité sérialisée (CONTRAT §4, gated) |
| GET | `/api/media/{id}/prix` | auth | panier/boutique |
| GET | `/api/media/{id}/tarif` | staff | |
| PUT/DELETE | `/api/media/{id}/tarif` | perm: TARIF_WRITE | |
| GET | `/api/media/{id}/tarif/historique` | perm: TARIF_READ/WRITE | |
| GET/PUT | `/api/tarifs-base`, `/api/tarifs-base/{type}` | TARIF_READ/WRITE | |
| POST | `/api/media/resolve-prix` | perm: TARIF_WRITE | [À CONFIRMER : appelant] |
| GET | `/api/devises`, `/{code}/taux`, `/convert` | staff (règle par défaut) | [À CONFIRMER : le front convertit côté client d'après CONTRAT §3] |
| POST | `/api/devises/refresh` | perm: TARIF_WRITE | Frankfurter |

## 8. Référentiel terrain (staff + périmètre)

| Méthode | Route | Notes |
|---|---|---|
| GET/POST/PUT/DELETE | `/api/programmes…` | périmètre `requireProgramme` |
| POST | `/api/programmes/{idProgramme}/activites` | **Phase 4 : périmètre contrôlé pour chaque groupement du corps** |
| GET/PUT/DELETE | `/api/activites…` | périmètre `requireActivite` |
| POST | `/api/activites/{id}/groupements` | **Phase 4 : perm: ACTIVITE_WRITE + périmètre de CHAQUE groupement** ; union sans doublon ; 404/400 `{message}` |
| GET/POST/PUT/DELETE | `/api/groupements…`, `/api/localisations/{idLocalisation}/groupements` | périmètre |
| GET/POST/PUT/DELETE | `/api/beneficiaires…`, `/api/groupements/{idGroupement}/beneficiaires(/lot)` | périmètre |
| GET/POST/PUT/DELETE | `/api/localisation…`, `/api/niveau-localisations…` | périmètre |
| GET/POST/PUT/DELETE | `/api/attribut-definitions…`, `/api/activites/{idActivite}/attribut-definitions` | ATTRIBUT_READ/WRITE |
| GET/POST/PUT/DELETE | `/api/valeur-attributs…` (+ sous-routes bénéficiaire/définition) | VALEUR_READ/WRITE |
| GET/POST/PUT/DELETE | `/api/personnes…` | CIN/téléphone masqués non-staff global (F-12) |

## 9. Recherche publique & espace

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/search/medias` | public | PRET uniquement |
| GET | `/api/search/{programmes,activites,attributs,valeurs,niveaux,localisations,groupements,beneficiaires}` | staff | `size ≤ 50` |
| GET | `/api/mon-espace/perimetre`, `/programmes`, `/activites` | auth | vue réduite au périmètre |

## 10. Audit

| Méthode | Route | Accès | Notes |
|---|---|---|---|
| GET | `/api/journal-audit` | perm: AUDIT_READ | |
| GET | `/api/journal-audit/entite/{entite}/{id}` | perm: AUDIT_READ | |
| GET | `/api/audit` | — | **doublon supprimé (LOT 8, D3)** — l'unique route est `/api/journal-audit` |

## 11. Routes à appelants inconnus — à trancher avec le front [À CONFIRMER]

| Route | Question |
|---|---|
| `POST /api/media/resolve-prix` | utilisé par un écran d'admin tarifs ? sinon retrait |
| `GET /api/devises/{code}/taux`, `/convert` | CONTRAT §3 : « front convertit » — reste-t-il un appel back ? |
| `GET /api/mon-espace/*` | écran front réel ? sinon retrait |
| `GET /api/programmes/{id}/medias` (+activites/groupements) | consommé par quel écran ? |
| `GET /api/media/{id}/liens` (auth) | appelant ? |
| `POST /api/auth/init` | une seule fois en prod ? retrait après bootstrap ? |

Règle de tranchage (D3) : suppression directe si aucun écran front ne
l'appelle, mitigation `git revert`.

---
*Généré le 30/12/2026 depuis `src/main/java/org/solohotseApi/controller/*` et
`SecurityConfig` (branche `arena/8ea2cb36-gestion-api`). Toute divergence entre
ce document et le code : le code fait foi ; signaler et corriger le document.*
