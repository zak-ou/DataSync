# SLI et SLO

Un SLI est une mesure observée. Un SLO est une cible sur une fenêtre glissante. Les valeurs ci-dessous sont des objectifs de référence à ajuster avec le produit ; elles ne remplacent pas une validation en charge.

## Objectifs proposés

| SLI | Formule | SLO | Fenêtre |
|---|---|---|---|
| Disponibilité HTTP | `1 - 5xx / total` | 99,9 % | 30 jours |
| Latence API | p95 `http_server_requests_seconds` | < 500 ms | 30 jours |
| Latence Push | p95 `datasync_sync_push_duration_seconds` | < 2 s | 30 jours |
| Latence Pull | p95 `datasync_sync_pull_duration_seconds` | < 1 s | 30 jours |
| Conflits en attente | `datasync_conflicts_pending` | < 50 pendant 10 min | 30 jours |
| Pool PostgreSQL | `active / max` | < 85 % | 30 jours |
| Scrape Prometheus | `up{job="datasync-server"}` | 100 % des scrapes | 30 jours |

## Budget d’erreur

Un SLO de disponibilité de 99,9 % sur 30 jours autorise environ 43 minutes d’indisponibilité. Les erreurs 5xx, les timeouts et un `up=0` prolongé consomment ce budget. Une indisponibilité planifiée doit être annoncée et, si possible, exclue par une fenêtre de maintenance documentée.

## Requêtes de référence

```promql
# Disponibilité sur 30 jours
1 - (
  sum(increase(http_server_requests_seconds_count{status=~"5.."}[30d]))
  /
  clamp_min(sum(increase(http_server_requests_seconds_count[30d])), 1)
)
```

```promql
# Latence API p95 sur 1 heure
histogram_quantile(0.95,
  sum by (le) (rate(http_server_requests_seconds_bucket[1h]))
)
```

```promql
# Part du budget d'erreur consommée (approximation)
sum(increase(http_server_requests_seconds_count{status=~"5.."}[30d]))
/
clamp_min(sum(increase(http_server_requests_seconds_count[30d])) * 0.001, 1)
```

## Interprétation

- **SLO respecté** : le taux d’erreur reste sous le budget. Ne pas augmenter la charge sans surveiller la latence.
- **Budget épuisé** : geler les changements risqués, restaurer la disponibilité, puis analyser les traces et les logs corrélés.
- **Peu de trafic** : un faible volume rend les ratios instables. Afficher le nombre de requêtes à côté du ratio et ne pas alerter sur un échantillon trop petit.
- **Latence Push** : distinguer une régression serveur d’un lot exceptionnellement gros. Vérifier la taille du lot et le pool JDBC avant de conclure.

Les SLO ne doivent pas devenir des tags de métriques. Ils se calculent dans Prometheus ou Grafana à partir des séries existantes.
