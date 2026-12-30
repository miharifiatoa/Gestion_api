# Benchmark dédié — procédure d'exécuter sur l'environnement de recette

> ⚠️ **[À CONFIRMER] non exécuté** : ce document décrit la procédure ; elle exige
> un environnement de recette dédié (application + PostgreSQL + MinIO, hors CI
> mutualisée et hors production). Aucune connexion à la production n'a été
> effectuée, conformément aux règles du projet.

## 1. Objectif

Mesurer sur recette ce que la **fumée CI** (`LoadSmokeIntegrationTest`,
LOT 5) ne peut pas prouver : latences réelles sous charge soutenue, comportement
du worker de traitement, effet des index (LOT 2), plafond du quota
téléchargements (LOT 4/6) en conditions proches de la production.

## 2. Prérequis (recette)

| Élément | Exigence |
|---|---|
| Machine de charge | hors du serveur d'application (sinon les mesures incluent la contention locale) |
| Application | profils de production (`DDL_AUTO=validate`), MinIO et antivirus joignables |
| Données | base seedée (`SeedInitializer`) + un jeu de médias représentatif (≥ 100 médias publiés) |
| Redis (optionnel) | si `TELECHARGEMENT_COMPTEUR=redis`, vérifier `redis-cli ping` |
| Observabilité | accès aux logs applicatifs ; actuator limité à `health,info` (pas de métriques) → relever les latences côté client uniquement |

## 3. Scénarios et commandes

### 3.1 Lecture publique (routes sans authentification)

Avec `hey` (binaire unique) ou équivalent `wrk` :

```bash
# 50 connexions concurrentes pendant 5 minutes
hey -z 300s -c 50 -t 30 'http://RECETTE:8080/api/search/medias?size=20'
hey -z 300s -c 50 -t 30 'http://RECETTE:8080/api/licences'
```

Avec `k6` (script JS) :

```javascript
import http from 'k6/http';
import { check } from 'k6';
export const options = { duration: '300s', vus: 50 };
export default function () {
  const r = http.get('http://RECETTE:8080/api/search/medias?size=20');
  check(r, { 'statut 2xx/4xx attendu': (res) => res.status < 500 });
}
```

### 3.2 Téléchargements authentifiés (quota)

Obtenir d'abord un token (connexion OTP) puis, pour UN acteur de test :

```bash
hey -z 120s -c 5 -t 30 -H "Authorization: Bearer ${TOKEN}" \
  'http://RECETTE:8080/api/telechargements/1'
```

Attendu : la première heure passe, puis **429 `{message}`** en série (le quota
n'est pas un test de débit mais de plafond — vérifier que le plafond par
heure est respecté et que la réponse reste 429, jamais 5xx).

## 4. Critères d'acceptation proposés (à valider avec ops)

| Mesure | Seuil proposé |
|---|---|
| Erreurs 5xx (lecture publique, 50 con.) | 0 sur 5 min |
| p50 latence `/api/search/medias?size=20` | < 200 ms |
| p95 latence lecture publique | < 800 ms [À CONFIRMER] selon volumétrie réelle |
| p95 latence téléchargement (URL signée) | < 1 000 ms [À CONFIRMER] |
| Réponses 429 du quota | statut et `{message}` corrects, jamais 5xx |

## 5. Après exécution

Consigner les résultats chiffrés dans un nouveau lot (`docs/lots/LOT_N.md`,
section « preuve ») avec : commande exacte, volumétrie, histogrammes `hey`/`k6`,
logs d'erreur applicatifs — et comparer à la fumée CI (p95 < 8 s, borne large).

## 6. Ce qui n'est PAS couvert

- Charge sur le worker de traitement média (pipeline MinIO → Tika → variantes) :
  scénario spécifique à concevoir (dépôt massif de fichiers), non inclus ici.
- Test d'intrusion / quota distribué multi-instances réel : voir `LOT_6.md` § 5.
