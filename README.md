# Gestion_api — back-end Solohotse

API REST Spring Boot pour la gestion des médias photo/vidéo (dépôt, validation,
tarification, licences, commandes, paiements, notifications) et du référentiel
terrain (programmes, activités, groupements, localisations, bénéficiaires).

> **Contrat front** : [`CONTRAT.md`](CONTRAT.md) — comportement HTTP figé à ne
> pas casser (`{message}` i18n, pagination Spring, DTOs). L'inventaire des
> routes est dans [`docs/ENDPOINTS.md`](docs/ENDPOINTS.md) (draft).

## Stack

| Composant | Version | Rôle |
|---|---|---|
| Java | 21 (temurin) | runtime |
| Spring Boot | 3.3.0 | web, sécurité, JPA, Redis ([plan de migration → 4.2.x](docs/plan-migration-boot-4.2.md)) |
| PostgreSQL | 16 | base (schéma 100 % Flyway, `ddl-auto=validate`) |
| Redis | 7 | quotas de téléchargement |
| MinIO | — | dépôt des fichiers médias |
| Flyway | géré Boot | migrations (`src/main/resources/db/migration`) |
| JJWT | 0.12.5 | jetons (révocables — claim `tv`) |
| springdoc | 2.6.0 | Swagger UI |

## Démarrage rapide

```bash
mvn -B spring-boot:run
```

Secrets **obligatoires** (aucune valeur par défaut silencieuse —
`SecretStartupValidator` bloque le démarrage) :

| Variable | Rôle |
|---|---|
| `DB_URL`, `DB_USER` | PostgreSQL (défauts : `jdbc:postgresql://localhost:5432/solohotse_db`, `postgres`) |
| `DB_PASSWORD` | mot de passe PostgreSQL — **pas de défaut** |
| `JWT_SECRET` | clé de signature des jetons |
| `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | dépôt médias |
| `BOOTSTRAP_SECRET` | protège le bootstrap `admin/admin` (sans ce secret, le compte n'est pas créé) |

Autres réglages utiles : `APP_CORS_ALLOWED_ORIGINS`, `APP_FRONT_URL`,
`APP_UPLOAD_MAX_SIZE_MB`, `APP_LOGIN_MAX_ATTEMPTS`, quotas OTP/téléchargement
(voir `src/main/resources/application.properties`, commenté).

Swagger : `/swagger-ui.html` (public selon `app.swagger.public`).

## Tests

```bash
mvn -B verify
```

Les tests d'intégration exigent PostgreSQL **et** Redis réels (schéma Flyway +
validate) ; en CI ce sont des services GitHub Actions. Variables locales :

```bash
IT_PG_HOST=localhost IT_PG_PORT=5432 IT_PG_DB=gestion_it \
IT_PG_USER=it IT_PG_PASSWORD=it_secret \
IT_REDIS_HOST=localhost IT_REDIS_PORT=6379 mvn -B verify
```

## CI

`.github/workflows/ci.yml` :

1. `verify` — JDK 21 temurin, PostgreSQL + Redis en services, `mvn -B verify`
   (annotations GHA `MVN_SUMMARY` / `MVN_ERRORS` / `TEST_FAILS` mono-lignes,
   log en artefact).
2. `scan-dependencies` — Trivy sur les dépendances Maven
   (HIGH/CRITICAL) ; **non bloquant** : signale, ne bloque pas.

## Documentation projet

- [`CONTRAT.md`](CONTRAT.md) — décisions produit figées (D1–D4) + contrats front.
- [`docs/lots/SUIVI.md`](docs/lots/SUIVI.md) — mémoire du projet (lots, CI,
  leçons). Un `docs/lots/LOT_N.md` par lot.
- [`docs/ENDPOINTS.md`](docs/ENDPOINTS.md) — inventaire des routes (draft).
- [`docs/plan-migration-boot-4.2.md`](docs/plan-migration-boot-4.2.md) — plan de
  migration Spring Boot 4.2.x (pas encore exécuté).

## Règles du dépôt

- Travail sur branche, jamais de push direct `main` ; un lot n'est clos qu'avec
  une CI verte.
- Aucun secret, aucune donnée personnelle dans le dépôt ou `docs/lots/`.
- Tout ce qui n'est pas prouvé par le code, un test ou un run CI est marqué
  `[À CONFIRMER]`.
