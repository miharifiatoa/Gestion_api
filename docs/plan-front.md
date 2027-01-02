# Plan front — intégration de l'API (DRAFT, accord requis avant code)

> **DRAFT Phase 4** — gate D4 : « Phase 4 front exige un accord avant code »
> (CONTRAT.md §1 et LOT_8 §6.3). Rien ici n'est implémenté côté front.
>
> ⚠️ Les constats **F-04 / F-26 / F-29** sont cités par l'analyse externe du
> 02/01/2027 (§5), dont le texte n'est **pas dans ce dépôt** — leurs libellés
> exacts sont donc [À CONFIRMER]. Le plan ci-dessous couvre les surfaces
> vérifiables dans le code et le CONTRAT ; le mapping F-xx ↔ section est une
> hypothèse à valider par le propriétaire avant tout travail.

## 0. Ce que le front doit savoir des évolutions backend (LOT 8 + phases 2→4)

| Évolution | Impact front | Référence |
|---|---|---|
| `GET /api/commandes/{id}` (F-03) | détail commande accessible (owner ou staff COMMANDE_READ) ; **404 anti-énumération** si autre client | CONTRAT §2 |
| Contrat montants verrouillé | `montantTotal = Σ prixUnitaire × quantite`, `quantite = 1` par ligne — le front peut recalculer le récap en confiance | `CommandeDtoContratTest` |
| `POST /api/notifications` (F-09) | écran admin d'envoi : **`audience` OBLIGATOIRE sans destinataire** (ADMIN\|TOUS) — plus de diffusion implicite ; 400 `{message}` sinon | Phase 4 |
| `POST /api/activites/{id}/groupements` | écran activités : nécessite `ACTIVITE_WRITE` (403 sinon, même staff) ; chaque groupement doit être **dans le périmètre** de l'utilisateur (403) | Phase 4 |
| `PATCH /api/acteurs/{id}/actif` (F-09) | toggle actif/inactif admin ; **409** si dernier admin-sys actif | Phase 3 |
| Auto-suppression refusée (F-24) | `DELETE /api/acteurs/{id}` sur soi → **409** `{message}` — l'UI doit ne proposer l'action qu'aux autres | Phase 2 |
| `GET /api/acteurs/acces/cibles/{type}/{idCible}/acteurs` (F-09) | écran d'accès : lister les acteurs d'une cible ; 400 si type inconnu | Phase 3 |
| Routes disparues (LOT 8, D3) | `POST /api/acteurs/login` et `GET /api/audit` **n'existent plus** — migrer sur `POST /api/auth/login` et `/api/journal-audit` | F-21 |
| Route série corrigée (F-21) | `GET /api/media-series/media/{idMedia}/series` (l'ancienne doublonne était morte) | LOT 8 |
| Reprise des dépôts | `POST /api/admin/reprise/apercu` (MEDIA_PUBLIER) | LOT 8 |
| Erreurs normalisées (F-10) | IAE → 400, ISE → 409, tout en `{message}` i18n — plus de 500 générique métier | LOT 8 |
| 423 Locked | brute-force compte **et IP** — l'UI doit gérer 423 (et pas seulement 429) | F-08 |
| JWT révocable (claim `tv`) | après invalidation (logout, changement de mot de passe, désactivation) → 401 générique : l'UI doit re-login proprement | F-07 |
| CIN/téléphone masqués (F-12) | masquage côté back, non-global : le front ne doit PAS tenter de démasquer ni de masquer lui-même | F-12 |

## 1. Hypothèse de mapping des constats [À CONFIRMER]

| Constat | Hypothèse (à valider avec le texte de l'analyse) | Section de ce plan |
|---|---|---|
| **F-04** | branchement front des écrans boutique/commandes sur le contrat DTO (cf. F-05 gated) | §2 A |
| **F-26** | écrans admin — acteurs/notifications/périmètres (nouveaux endpoints F-09 + corrections Phase 4) | §2 B |
| **F-29** | robustesse UX des erreurs contractuelles (403/409/423/429/404 `{message}`) | §2 C |

## 2. Phases front proposées (ordre de validation)

### A. Boutique & commandes (s'appuie sur le gate F-05)
1. **Pré-requis F-05** : valider les 4 écrans `CartPage`, `CheckoutPage`,
   `CommandesTab`, `PaymentStatus` sur le branchement `CommandeDto` — les
   entités `Commande` restent sérialisées tant que cette validation n'est pas
   faite (CONTRAT §4). **Ce gate n'est pas levé.**
2. `PaymentStatus` : polling `POST /api/paiements/{id}/verifier` (pas de
   webhook signé — CONTRAT §3) + reprise après rafraîchissement via
   `GET /api/commandes/{id}`.
3. `CommandesTab` : liste paginée + détail F-03 ; gérer le 404 anti-énumération.
4. Conversion de devise **côté client** (CONTRAT §3) — le back reste source des
   montants débités.

### B. Écrans admin
1. Notifications : formulaire d'envoi (destinataire OU audience explicite) +
   inbox/badge (déjà contractuels).
2. Acteurs : toggle `PATCH /{id}/actif` (409 dernier admin), suppression
   (409 auto-suppression), gestion des accès avec
   `GET /api/acteurs/acces/cibles/...`.
3. Activités : rattachement groupements — désactiver le bouton sans
   `ACTIVITE_WRITE`, gérer 403 périmètre par groupement.
4. Reprise : écran `POST /api/admin/reprise/apercu` (MEDIA_PUBLIER).

### C. Robustesse UX (contrat erreurs)
1. Réécriture du handler HTTP front : tout 4xx/5xx rend `message` (FR/EN).
2. États dédiés : 403 (périmètre/permission), 409 (état incompatible),
   423 (brute-force), 429 (quota), 404 (anti-énumération — ne pas distinguer
   « introuvable » de « pas le vôtre »).
3. 401 → purge du jeton local + re-login (JWT révocable).

### D. Règles transverses
- Pagination `content/totalElements/totalPages` ; plafond `size ≤ 50` sur
  `/api/search/*`.
- `Idempotency-Key` sur l'initiation de paiement (CORS déjà autorisé).
- Upload en 3 temps : `POST /api/media/uploads` → PUT présigné MinIO →
  `POST /api/media/{id}/confirm` (plafond taille côté back sur déclaré ET réel).

## 3. Décisions à trancher par le propriétaire

1. **Confirmer les libellés exacts de F-04/F-26/F-29** (texte de l'analyse §5,
   hors dépôt) et valider le mapping de §1.
2. Confirmer l'écran consommateur des routes [À CONFIRMER] de
   `docs/ENDPOINTS.md` §11 (appelants inconnus) — retrait si sans appelant (D3).
3. Valider l'ordre des phases front (A→D) et qui pilote le dépôt front.
4. Rappeler que la **conversion de devise reste côté front** (D1, CONTRAT §3) —
   tout écart devra modifier CONTRAT.md d'abord.
