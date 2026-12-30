# LOT 5 — Suites validées 3 & 4 : i18n des messages + fumée sous charge

## 1. Point de départ et périmètre

- **Branche** : `arena/1b1254b7-gestion-api`
- **Commit de départ** : `2ef69c3` (LOT 4, CI verte run `52777211420`, 188 tests)
- **Périmètre** :
  3. i18n des messages d'erreur (contrat `{message}` restant en français)
  4. Tests de charge légers sur les routes publiques

## 2. Ce qui a été corrigé

### 2.1 i18n des messages d'erreur — infrastructure — nouveau
- **Choix contractuel** : le **français reste la langue du contrat**. `messages.properties`
  (français) est le fallback de TOUTES les locales ; `messages_en.properties`
  n'est servi que si le client envoie explicitement `Accept-Language: en`.
  Les clients existants ne voient aucun changement.
- **Infrastructure** :
  - `I18nConfig` : `MessageSource` (UTF-8, `fallbackToSystemLocale=false`,
    **defaultLocale=FR** — une locale non traduite, ex. malgache, retombe sur le
    français) + `AcceptHeaderLocaleResolver` (FR par défaut, FR/EN supportées) ;
  - `Messages` : point d'accès unique (`t(cle, args…)` — clé inconnue → la clé
    elle-même, jamais d'exception envoyée au client) ;
  - `GlobalExceptionHandler` : les 4 messages génériques passent par `Messages`.
- **Clés** : `erreur.interne`, `erreur.acces.refuse`, `erreur.introuvable`,
  `erreur.requete.refusee` (fr + en). Les messages MÉTIER (panier vide,
  consentement…) restent des littéraux français dans les services — leur
  traduction se fera clé par clé au besoin, sans changer le contrat.
- **Fichiers** : `I18nConfig.java`, `Messages.java`, `messages.properties`,
  `messages_en.properties`, `GlobalExceptionHandler.java`
- **Tests** : `GlobalExceptionHandlerTest` (+3) — fr = langue du contrat ;
  `Accept-Language: en` → traduit ; locale non traduite (`mg`) → français.
- **Leçon CI** : en tranche `@WebMvcTest` notre `LocaleResolver` n'était pas
  chargé → la JVM du runner (en_US) dictait la locale → « Access denied » au
  lieu de « Accès refusé ». Fix : `@Import(I18nConfig.class)` dans
  `SecurityWebTest` (le resolver à défaut FR s'applique aussi en tranche web).

### 2.2 Fumée sous charge légère sur les routes publiques — nouveau
- **Approche** : Gatling écarté (outillage Scala/lourd à valider à l'aveugle) —
  remplacé par un test JUnit d'intégration avec l'application RÉELLE démarrée
  (`@SpringBootTest(RANDOM_PORT)`) sur le PostgreSQL du workflow CI.
- **`LoadSmokeIntegrationTest`** : 100 requêtes / concurrence 20 sur
  `/api/search/medias` et `/api/licences` (routes publiques) via HttpClient
  Java 21. Assertions : **zéro 5xx et zéro échec transport** ; p95 < 8 s
  (borne CI généreuse — c'est une fumée de non-régression, PAS un benchmark).
  Ignoré proprement hors CI (`IT_PG_HOST` absent).
- **Fichier** : `LoadSmokeIntegrationTest.java` (nouveau)
- **Preuve** : passe en CI (run `52779236550` — app réelle démarrée sur PG,
  100 requêtes concourantes, 0 erreur).

## 3. Itérations CI

| Commit | Run | Résultat | Cause / leçon |
|---|---|---|---|
| `25dcd00` | `52777907441` | ❌ compilation | `LocaleContextHolder.reset()` n'existe pas → `resetLocaleContext()`. |
| `cc3a2b6` | `52778297776` | ❌ 6 échecs | Le `@ControllerAdvice` est chargé en tranche `@WebMvcTest` : son bean `Messages` doit être importé (comme `AccesGuard`) ; et sans notre `LocaleResolver`, la JVM (en_US) imposait l'anglais. |
| `0521237` | `52779236550` | ✅ **192 tests** | — |

## 4. Impact sur le contrat front

- **Aucune rupture** : sans `Accept-Language`, tout reste en français
  (fallback garanti par défautLocale FR, même sur une JVM anglophone).
- Nouveau : un client envoyant `Accept-Language: en` reçoit les messages
  génériques en anglais (les messages métier restent français pour l'instant).
- Aucun endpoint ni DTO modifié.

## 5. Non résolu et actions manuelles à ma charge

- Les messages MÉTIER (service/commande/paiement) ne sont pas encore clés :
  externalisation progressive possible à la demande (l'infrastructure est prête).
- Le test de charge est une **fumée** : un vrai benchmark nécessite un
  environnement dédié (le runner CI est mutualisé) — voir LOT_3 § 5.
- Traductions `messages_en.properties` limitées aux 4 clés génériques ; à
  compléter si l'anglais devient requis côté SPA.

## 6. Lot suivant — AUCUN (les 4 suites validées sont livrées)

| Suite (LOT_3 § 6) | État | Preuve |
|---|---|---|
| 1. Seeds base fraîche | ✅ | `SeedInitializer` + intégration PG (run `52779236550`) |
| 2. Quota téléchargements | ✅ | 429 testé + bug `ResponseStatusException`→500 corrigé au passage |
| 3. i18n messages | ✅ | contrat français préservé, `Accept-Language: en` optionnel |
| 4. Charge légère routes publiques | ✅ | `LoadSmokeIntegrationTest` vert en CI |

Suites envisageables (nouvelle demande) : externalisation des messages métier,
compteur de quota distribué (Redis), benchmark dédié sur recette.
