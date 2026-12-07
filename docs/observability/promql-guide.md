# Guide PromQL

Les requêtes ci-dessous supposent le job `datasync-server` et les métriques du [catalogue](metrics-catalog.md). Utiliser `rate(...[5m])` pour un débit et `histogram_quantile` pour les percentiles.

## Disponibilité

```promql
up{job="datasync-server"}
```

```promql
sum(rate(http_server_requests_seconds_count[5m]))
```

## Latence HTTP

```promql
histogram_quantile(0.95,
  sum by (le) (rate(http_server_requests_seconds_bucket[5m]))
)
```

```promql
histogram_quantile(0.95,
  sum by (le, uri) (rate(http_server_requests_seconds_bucket[5m]))
)
```

Toujours agréger par `le` avant `histogram_quantile`. Ne pas moyenner des percentiles.

## Taux d’erreur

```promql
sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
/
clamp_min(sum(rate(http_server_requests_seconds_count[5m])), 0.001)
```

`clamp_min` évite une division par zéro quand aucun trafic n’est observé.

## Push et Pull

```promql
sum by (outcome) (rate(datasync_sync_push_operations_total[5m]))
```

```promql
histogram_quantile(0.95,
  sum by (le) (rate(datasync_sync_push_duration_seconds_bucket[5m]))
)
```

```promql
sum(rate(datasync_sync_pull_events_total[5m]))
```

```promql
sum(rate(datasync_sync_push_batch_size_sum[5m]))
/
clamp_min(sum(rate(datasync_sync_push_batch_size_count[5m])), 0.001)
```

## Rejeux

```promql
sum(rate(datasync_idempotency_replays_total[5m]))
/
clamp_min(sum(rate(datasync_sync_push_operations_total[5m])), 0.001)
```

Un ratio supérieur à 1 indique plus de résultats rejoués que d’opérations nouvellement traitées sur la fenêtre. Vérifier le comportement du client avant d’y voir une anomalie serveur.

## Conflits

```promql
datasync_conflicts_pending
```

```promql
sum by (strategy) (rate(datasync_conflicts_resolved_total[5m]))
```

```promql
histogram_quantile(0.95,
  sum by (le, strategy) (rate(datasync_conflicts_resolution_duration_seconds_bucket[5m]))
)
```

## Sécurité

```promql
sum by (principal_type, outcome) (rate(datasync_security_authentication_attempts_total[5m]))
```

```promql
sum(rate(datasync_security_authorization_denied_total[5m]))
```

## HikariCP

```promql
hikaricp_connections_active{pool="HikariPool-1"}
/
clamp_min(hikaricp_connections_max{pool="HikariPool-1"}, 1)
```

```promql
histogram_quantile(0.95,
  sum by (le) (rate(hikaricp_connections_acquire_seconds_bucket{pool="HikariPool-1"}[5m]))
)
```

## JVM

```promql
sum(jvm_memory_used_bytes{area="heap"})
/
clamp_min(sum(jvm_memory_max_bytes{area="heap"}), 1)
```

```promql
histogram_quantile(0.95, sum by (le) (rate(jvm_gc_pause_seconds_bucket[5m])))
```

## Bonnes pratiques

- Fenêtre de 5 minutes pour les alertes, 1 heure ou 24 heures pour les tableaux de bord ;
- utiliser `sum by (...)` avec un nombre de valeurs borné ;
- ne jamais grouper par une étiquette UUID ou un champ libre ;
- préférer `clamp_min` aux divisions non protégées ;
- tester une requête dans Prometheus avant de l’ajouter à une alerte.
