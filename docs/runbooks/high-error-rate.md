# Runbook · Taux d’erreur élevé

**Alertes liées :** `DatasyncHighHttp5xxRate`, `DatasyncHighPushFailureRate`.

## Symptômes

- plus de 5 % de réponses HTTP 5xx pendant 5 minutes ;
- plus de 10 % d’opérations Push `FAILED` ou `REJECTED` ;
- erreurs visibles dans les logs corrélés.

## Vérifications

```promql
sum by (uri, status) (rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
```

```promql
sum by (outcome) (rate(datasync_sync_push_operations_total[5m]))
```

1. Identifier la route et le statut dominants.
2. Prendre un `requestId` dans les logs et suivre la requête.
3. Distinguer une erreur technique (500) d’un rejet métier représentable (4xx).
4. Vérifier PostgreSQL, le pool JDBC, le disque et les erreurs de migration.
5. Vérifier si le taux de 429 augmente : le limiteur n’est pas une panne serveur.
6. Consulter la dernière release et les changements de configuration.

## Actions

- 500 global : appliquer le [runbook serveur indisponible](datasync-unavailable.md).
- 500 sur une route : protéger la fonctionnalité, désactiver un changement récent, conserver les logs.
- 429 : expliquer la limite `SECURITY_RATE_LIMIT_PER_MINUTE` au client ; ne pas la désactiver sans analyse.
- Rejets Push : vérifier le contrat, la taille et les permissions ; un rejet attendu n’est pas une erreur technique.
- Conflits : vérifier le statut `CONFLICT` et le [runbook conflits](conflict-backlog.md).

## Post-incident

Ajouter un test de régression sur le statut observé. Vérifier que les erreurs ne contiennent ni payload, ni secret, ni message brut dans la réponse.
