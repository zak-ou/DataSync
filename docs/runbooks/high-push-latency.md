# Runbook · Latence Push élevée

**Alertes liées :** `DatasyncHighPushLatency`, `DatasyncHighReplayRate`.

## Symptômes

- p95 de `datasync_sync_push_duration_seconds` supérieur à 2 secondes pendant 5 minutes ;
- lots plus lents, timeouts client, files locales qui grossissent ;
- éventuellement une hausse du pool PostgreSQL ou des pauses GC.

## Vérifications

```promql
histogram_quantile(0.95, sum by (le) (rate(datasync_sync_push_duration_seconds_bucket[5m])))
```

```promql
sum(rate(datasync_sync_push_batch_size_sum[5m])) / clamp_min(sum(rate(datasync_sync_push_batch_size_count[5m])), 0.001)
```

```promql
hikaricp_connections_active{pool="HikariPool-1"} / clamp_min(hikaricp_connections_max{pool="HikariPool-1"}, 1)
```

```promql
sum(rate(datasync_idempotency_replays_total[5m])) / clamp_min(sum(rate(datasync_sync_push_operations_total[5m])), 0.001)
```

1. Comparer la taille moyenne des lots avant et pendant l’incident.
2. Vérifier la latence d’acquisition JDBC et les connexions en attente.
3. Ouvrir une trace Push dans Jaeger et identifier le span dominant.
4. Rechercher des verrous de projet ou des transactions longues dans PostgreSQL.
5. Vérifier que le client ne renvoie pas agressivement le même lot (rejeux).
6. Vérifier l’état CPU, heap et GC de la JVM.

## Actions

- Réduire temporairement la taille maximale du lot côté client si le serveur est saturé.
- Si le pool est saturé, appliquer le [runbook PostgreSQL](database-pool-saturation.md), ne pas augmenter la taille sans mesurer.
- Si un tenant envoie un lot exceptionnel, isoler la requête et vérifier les limites du contrat Push.
- Si le taux de rejeux est élevé, examiner la politique de retry et le délai d’acquittement du client.
- Si la latence vient d’une résolution de conflit, consulter le [runbook conflits](conflict-backlog.md).

## Critère de retour

p95 inférieur à 2 secondes pendant au moins 15 minutes, pool sous 85 %, aucune accumulation de rejeux anormale.

## Post-incident

Comparer avec la charge et la taille des lots. Ajouter un budget de latence par étape dans les traces et un test de charge si la régression est reproductible.
