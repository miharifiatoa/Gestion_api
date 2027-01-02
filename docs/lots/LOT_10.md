# LOT 10 — Phase 3 : endpoints manquants (F-03 + F-09)

## 1. Point de départ et périmètre

- **Branche** : `arena/8ea2cb36-gestion-api`, départ après LOT 9 (`61bdfc4`,
  CI `53281292923` ✅ 224 tests).
- **Directive** : « enchaîner toutes les phases, drafts en dernier » — Phase 3
  fondée sur la liste « À créer » de l'analyse §5 (considérée validée par
  l'ordre d'enchaîner ; les routes à appelants inconnus sont conservées et
  tranchées plus tard dans `docs/ENDPOINTS.md` §11).
- **Périmètre** : F-03 (détail commande) + F-09 (notifications, actif,
  groupements, cibles d'accès).

## 2. Ce qui a été corrigé

### 2.1 F-03 — `GET /api/commandes/{id}` — ❌→✅
- `CommandeService.chercher(id, idActeur, staff)` : `Optional` filtrée owner ;
  staff = `COMMANDE_READ` ou `ALL`.
- Endpoint : owner ou staff → `200` ; sinon **404** `{"message"}`
  (`erreur.paiement.commande.introuvable`) — anti-énumération.

### 2.2 F-09 — quatre endpoints manquants — ❌→✅
- `POST /api/notifications` (201, `NOTIFICATION_WRITE`) :
  `NotificationService.CreationDemande` (record) + `creerDepuis` — type/audience
  énumérés (inconnu → IAE 400) ; `idDestinataire` → DIRECT, sinon audience.
- `PATCH /api/acteurs/{id}/actif` (`ACTEUR_WRITE`) :
  `ActeurService.definirActif(id, actif)` ; 400 champ manquant ; **409 dernier
  admin-sys** ; garde identique au delete.
- `POST /api/activites/{id}/groupements` (`ACTIVITE_WRITE` via règle URL à
  l'origine) : union anti-doublon ; 404/400 `{message}` ; `scope.requireActivite`.
- `GET /api/acteurs/acces/cibles/{type}/{idCible}/acteurs`
  (`ACTEUR_READ`) : `ActeurCiblesController` +
  `ActeurAccesRepository.findActeurIdsByTypeAccesAndIdCible` (@Query DISTINCT) ;
  400 type inconnu.
- Tests : `F03CommandeDetailEndpointTest`, `F09NotificationCreationEndpointTest`,
  `F09ActeurActifPatchTest`, `F09ActeurCiblesEndpointTest`,
  `F09ActiviteGroupementsEndpointTest` — stubs acteur à permissions (varargs)
  via `findByIdWithRoleAndPersonne`.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `739b4a6` | `53281749841` | ❌ 403 inattendus + context failure | **Les autorités du filtre JWT viennent du rôle EN BASE** : stubs `Acteur` avec `Set.of()` → les gardes `@PreAuthorize` refusent. Le slice `ActeurController` exige aussi `@MockBean AccesService` + `ScopeService` (sinon ApplicationContext failure en cascade). |
| `b5779f0` | `53282092449` | ✅ **241 tests** | Stubs avec la permission attendue (varargs) + MockBeans manquants. |

Leçons : stubber le rôle EN BASE avec la permission attendue ; lister les
dépendances du contrôleur AVANT d'écrire le slice.

## 4. Impact sur le contrat front

Nouveaux endpoints (tous `{message}` i18n/FR) — détaillés dans
`docs/ENDPOINTS.md` :

- `GET /api/commandes/{id}` — owner ou staff `COMMANDE_READ`, sinon 404
  anti-énumération ;
- `POST /api/notifications` — staff `NOTIFICATION_WRITE` → 201 (corps :
  type/idDestinataire/audience/titre/message/categorie/lien/ressourceType/
  ressourceId) ;
- `PATCH /api/acteurs/{id}/actif` — `{"actif": bool}` ; 409 dernier admin-sys ;
- `POST /api/activites/{id}/groupements` — `{"groupements":[ids]}` →
  `{"groupements":[...]}` triés ;
- `GET /api/acteurs/acces/cibles/{type}/{idCible}/acteurs` → `{"acteurIds":[...]}`.

## 5. Non résolu et actions manuelles à ma charge

- `POST /api/activites/{id}/groupements` : permission explicite + périmètre par
  groupement — **corrigé dans LOT 11** (instruction explicite).
- Audience de `POST /api/notifications` par défaut TOUS — **corrigé dans
  LOT 11** (instruction explicite).
- Drafts `ENDPOINTS.md` + plan front : en dernier (directive).
- F-05 (gate écrans front) toujours ouvert.

## 6. Lot suivant — proposé (validation requise)

Phase 4 : scan CVE en CI + évaluation Boot + README + drafts, puis les
corrections d'instruction (audience, périmètre groupements, contrat commandes).
