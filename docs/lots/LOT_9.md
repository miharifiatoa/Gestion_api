# LOT 9 — Phase 2 : chemin d'audit unique (F-23) + refus d'auto-suppression (F-24)

## 1. Point de départ et périmètre

- **Branche** : `arena/8ea2cb36-gestion-api`, départ après LOT 8 (`2e25816`,
  CI `53278961779` ✅ 223 tests).
- **Directive** (session, cf. LOT_8 §6) : « enchaîner toutes les phases, puis
  rédiger les drafts en dernier » — Phase 2 sans pause de validation.
- **Périmètre** : F-23 (audit unique) puis F-24 (auto-suppression).

## 2. Ce qui a été corrigé

### 2.1 F-23 — chemin d'audit unique — ❌→✅
- `AuditService` **supprimé** ; les 5 services (`Commande`, `MediaEdit`,
  `Paiement`, `Panier`, `Tarif`) sont basculés sur `AuditTrailService`
  (champ + import + **paramètre du constructeur explicite** `PaiementService`).
- Surcharge `AuditTrailService.log(action, entite, idEntite, details)`
  (succès implicite) pour ne pas dupliquer les appels 5-arg.
- `hibernate-envers` retiré du `pom.xml` (plus d'injection Envers).
- Mocks des tests services rebasés sur `mock(AuditTrailService.class)`.
- Résultat : un seul mécanisme d'audit (avant : trois chemins — AuditService
  maison, AuditTrailService, Envers — dont certains silencieux).

### 2.2 F-24 — refus d'auto-suppression d'acteur — ❌→✅
- `ActeurController.delete(id, @AuthenticationPrincipal Long me)` :
  `Objects.equals(id, me)` → **409** `{"message"}`
  = clé i18n `erreur.acteur.autosuppression` (FR/EN), champ `Messages` ajouté.
- Les gardes existants (dernier admin-sys 409, personne partagée conservée)
  sont inchangés.

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `757d379` | `53281027266` | ❌ | Swapper le champ `private final` de `PaiementService` ne suffit pas : le **paramètre du constructeur explicite** `AuditService audit,` doit l'être aussi. |
| `61bdfc4` | `53281292923` | ✅ **224 tests** | — |

Leçon : avec un constructeur explicite, modifier le champ ET le paramètre.

## 4. Impact sur le contrat front

- Aucun endpoint d'audit exposé (interne) — comportement HTTP inchangé, l'audit
  est simplement fiable (chaque action passe par `AuditTrailService`).
- `DELETE /api/acteurs/{id}` sur soi-même : **409** `{message}` (avant :
  suppression possible → verrouillage de sa propre session). Écran front
  « supprimer un compte » à n'exposer que pour autrui.
- Envers retiré : aucune table `*_aud` attendue par le front.

## 5. Non résolu et actions manuelles à ma charge

- F-22/F-16 : recette (hors code).
- Drafts `ENDPOINTS.md` / README / plan front : prévus **en dernier** (directive).
- Rien d'autre — Phase 3 prend la suite dans le même push de phases.

## 6. Lot suivant — proposé (validation requise)

Phase 3 (F-03 `GET /api/commandes/{id}` → F-09 un endpoint à la fois),
toujours sous la directive « enchaîner les phases » ; le gate
« ENDPOINTS.md validé AVANT Phase 3 » est interprété comme levé par la
directive, le draft arrivant en dernier (assumption documentée, réfutable).
