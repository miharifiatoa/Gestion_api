# CONTRAT — API Gestion (Solohotse)

> Constat de référence : analyse checklist du 02/01/2027 ; décisions produit du
> jour même (D1–D4). Ce document FIGE le comportement actuel du backend comme
> contrat : toute divergence future doit passer par une modification explicite
> ici + validation du propriétaire avant code.

## 1. Décisions produit (D1–D4, 02/01/2027)

| N° | Décision |
|---|---|
| **D1** | `CONTRAT.md` consigne le comportement ACTUEL tel quel — aucune rupture volontaire du contrat front. |
| **D2** | Garder l'existant : GPS stripé pour les non-staff (F-02) ; raccourci `admin/admin` conservé derrière le secret de bootstrap (F-06) ; `GET /api/auth/status` anonyme conservé ; actuator ABSENT du pom (même `health` non servi, F-27). |
| **D3** | Nettoyages F-21 par SUPPRESSION DIRECTE : login legacy `POST /api/acteurs/login`, doublon `GET /api/audit`, route reprise doublée, route série doublée. Risque d'appelant front inconnu accepté ; mitigation = restauration par `git revert`. |
| **D4** | Ordre : `CONTRAT.md` → résidus Phase 1 (F-14, F-12, F-07, F-08, F-10, F-20 ; tranche F-06 annulée par D2) → F-21 (D3) → Phase 2. La Phase 3 (endpoints) reste bloquée derrière la validation de `ENDPOINTS.md` ; la Phase 4 front exige un accord avant code. |

## 2. Contrats stables (à ne pas casser)

- **Auth** : réponse `{token, idActeur, permissions, acces, firstLogin…}` ; JWT Bearer ; le filtre recharge l'acteur à chaque requête (désactivation et permissions effectives immédiates).
- **Erreurs** : corps `{"message": "…"}` ; **français par défaut** (toute locale non explicitement `en`, indépendamment de la locale de la JVM du serveur) ; `Accept-Language: en` → variante anglaise.
- **Pagination** : `content` / `totalElements` / `totalPages` ; `/api/search/*` plafonné `size ≤ 50`.
- **Upload** : préparation (`POST`) → PUT présigné MinIO → confirmation (`POST /{id}/confirm`) ; plafond vérifié sur la taille déclarée ET réelle.
- **Idempotence** : `Idempotency-Key` sur l'initiation de paiement.
- **Téléchargement** : achat requis (403), quota par acteur (429 `{message}`), URL signée courte.
- **Audit** : IP/User-Agent jamais sérialisés hors `AUDIT_READ`.

## 3. Divergences ASSUMÉES vis-à-vis de la checklist d'origine (conservées, D1/D2)

| Point | Comportement contrat | Checklist d'origine |
|---|---|---|
| Verrouillage brute-force | **423** Locked | 429 |
| Notification d'un autre destinataire | **403** | 404 anti-énumération |
| CIN/téléphone dans `Personne` | masqués (`*`) pour le staff non global (F-12, durcissement) | — |
| GPS/OCR/clé objet/mineur/consentement | stripés des vues publiques et pour les non-staff | — |
| `admin/admin` sur base vide | autorisé **seulement** avec `X-Bootstrap-Secret` valide | retrait total |
| `GET /api/auth/status` | `permitAll` anonyme | protégé |
| Actuator | absent du pom (rien n'est exposé) | `health,info,metrics` staff |
| Erreurs métier `IAE/ISE` hors mappage local | 400 / 409 via `GlobalExceptionHandler` avec message i18n (durcissement F-10) | 4xx dédiés par contrôleur |
| `DebugAdvice` | conservé, sanitisé (message stable, journalisé serveur), réponse texte brut | suppression |
| Réconciliation PSP | cron serveur + rapprochement strict (pas de webhook signé) | webhook |
| Devise | back = source unique des montants débités (`DeviseService`) ; Frankfurter = référence back | front convertit |

## 4. Entités vs DTO (état et trajectoire)

Encore sérialisés en entité (évolution gated) : `Commande` (branchement `CommandeDto`
F-05 exigé AVANT : validation front des écrans `CartPage`, `CheckoutPage`,
`CommandesTab`, `PaymentStatus`), `JournalAudit`, `Licence` (route publique
`GET /api/licences`), `Personne` (lecture via `PersonneDto` masqué depuis F-12,
écriture toujours par entité).

## 5. Infra de test (écart assumé)

Bases jetables : **services GitHub Actions natifs** (`postgres:16-alpine`,
`redis:7-alpine`) au lieu de Testcontainers (probe Docker JVM incompatible avec
le runner, cf. LOT_3 § 2.4). Jamais la prod ni `application-local` pour les tests.

## 6. Reste hors code [À CONFIRMER] (propriétaire/ops/PSP)

rotation des secrets de l'ancien `application-local.properties` · config prod
réelle (profil explicite, `minio.url` public/interne, CORS, nombre d'instances) ·
`FLYWAY_BASELINE_VERSION` si migrations manuelles prod · recette MinIO/ClamAV +
benchmark (`docs/benchmark_recette.md`) · bac à sable PSP · quota Redis en vrai
multi-instances.
