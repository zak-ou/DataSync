# Alertes

Prometheus évalue neuf règles dans `infra/observability/prometheus/rules/datasync-alerts.yml`. Alertmanager les regroupe et applique une inhibition des avertissements lorsqu’un incident critique du même nom est actif.

## Catalogue

| Alerte | Sévérité | Condition | Runbook |
|---|---|---|---|
| `DatasyncServerDown` | critical | `up=0` pendant 2 min | [Serveur indisponible](../runbooks/datasync-unavailable.md) |
| `DatasyncHighHttp5xxRate` | critical | Plus de 5 % de 5xx pendant 5 min | [Taux d’erreur](../runbooks/high-error-rate.md) |
| `DatasyncApiUnavailable` | warning | Serveur scrapeable mais aucun trafic HTTP pendant 10 min | [Serveur indisponible](../runbooks/datasync-unavailable.md) |
| `DatasyncHighPushLatency` | warning | p95 Push supérieur à 2 s pendant 5 min | [Latence Push](../runbooks/high-push-latency.md) |
| `DatasyncHighPushFailureRate` | warning | Plus de 10 % de Push FAILED/REJECTED pendant 5 min | [Taux d’erreur](../runbooks/high-error-rate.md) |
| `DatasyncConflictBacklog` | warning | Plus de 50 conflits en attente pendant 10 min | [Conflits](../runbooks/conflict-backlog.md) |
| `DatasyncHighReplayRate` | warning | Plus de 50 % de rejeux pendant 10 min | [Latence Push](../runbooks/high-push-latency.md) |
| `DatasyncDatabasePoolSaturation` | critical | Plus de 85 % du pool Hikari utilisé pendant 5 min | [Pool PostgreSQL](../runbooks/database-pool-saturation.md) |
| `DatasyncHighHeapUsage` | warning | Heap supérieur à 90 % pendant 5 min | [Mémoire](../runbooks/high-memory-usage.md) |

## Alertmanager

```yaml
route:
  receiver: default
  group_by: ["alertname", "severity", "service"]
  group_wait: 30s
  group_interval: 5m
  repeat_interval: 4h
```

Le récepteur `default` ne notifie aucun service externe dans le dépôt. C’est volontaire : aucune adresse, aucun webhook et aucun secret ne sont versionnés. En production, ajouter un récepteur e-mail, Slack, PagerDuty ou un webhook signé, puis tester une alerte.

L’inhibition suivante évite de recevoir un avertissement quand un incident critique du même nom et du même service est déjà actif :

```yaml
inhibit_rules:
  - source_matchers: ["severity=critical"]
    target_matchers: ["severity=warning"]
    equal: ["alertname", "service"]
```

## Validation

```sh
docker run --rm --entrypoint promtool \
  -v "$PWD/infra/observability/prometheus:/etc/prometheus" \
  -v "$PWD/target/promtool-secrets:/etc/prometheus/secrets" \
  prom/prometheus:v2.54.1 check config /etc/prometheus/prometheus.yml
```

Le résultat attendu indique `SUCCESS: 9 rules found`.

## Fausses alertes

- **Aucun trafic** : les ratios d’erreur peuvent être vides ; `clamp_min` évite la division par zéro mais un dénominateur artificiel peut masquer un manque de trafic. `DatasyncApiUnavailable` couvre ce cas.
- **Prometheus redémarre** : `up=0` peut déclencher si le scrape dure plus de 2 minutes.
- **JVM fraîchement démarrée** : les métriques de heap et de pool sont disponibles après le premier scrape.
- **Politique de sévérité** : ne pas désactiver une alerte critique sans runbook et sans ticket de suivi.
