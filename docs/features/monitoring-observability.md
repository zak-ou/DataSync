# Monitoring et observabilité

DataSync expose un état de santé, des métriques Micrometer, des traces OpenTelemetry et des journaux corrélés. Cette couche observe le serveur sans modifier le contrat Push/Pull et sans exposer d’identifiant métier dans Prometheus.

## Démarrage rapide

Depuis la racine du dépôt, renseigner au minimum les variables du fichier local :

- `OBSERVABILITY_SCRAPE_TOKEN` : jeton aléatoire réservé au scrape Prometheus ;
- `GRAFANA_ADMIN_PASSWORD` : mot de passe local de Grafana ;
- `DB_PASSWORD` : mot de passe PostgreSQL local.

Démarrer PostgreSQL puis la pile d’observabilité :

```sh
docker compose up -d --wait
docker compose --profile observability up -d
```

Démarrer ensuite le serveur en profil dev avec les mêmes variables, dont `OBSERVABILITY_SCRAPE_TOKEN` et `TRACING_ENABLED=true`. Les interfaces locales sont :

| Service | URL | Usage |
|---|---|---|
| Actuator health | http://localhost:8080/actuator/health | État global sans détail sensible |
| Actuator Prometheus | http://localhost:8080/actuator/prometheus | Métriques, jeton d’infrastructure obligatoire |
| Prometheus | http://localhost:9090 | Requêtes, cibles et alertes |
| Grafana | http://localhost:3000 | Six tableaux de bord provisionnés |
| Jaeger | http://localhost:16686 | Recherche de traces |
| Alertmanager | http://localhost:9093 | Alertes actives et silences |

## Ce qui est mesuré

- disponibilité HTTP et latence des routes, par URI et statut, avec des buckets bornés ;
- débit Push/Pull, taille des lots, opérations par résultat et rejeux idempotents ;
- journal des changements, allocation de curseur et conflits en attente ou résolus ;
- authentifications, refus d’autorisation, limiteur de débit et révocations de credentials ;
- ressource JVM, pools HikariCP, disque et état de la base via Actuator.

Les métriques métier sont mises à jour après le commit de la transaction lorsqu’elles décrivent une mutation. Un rollback ne laisse donc aucun compteur avancé. Une panne du registre de métriques est journalisée et n’échoue jamais une synchronisation.

## Configuration

| Variable | Défaut | Rôle |
|---|---|---|
| `OBSERVABILITY_SCRAPE_TOKEN` | vide | Jeton bearer du scrape ; vide désactive l’accès au endpoint |
| `OBSERVABILITY_CONFLICT_REFRESH_INTERVAL` | `30s` | Cadence de rafraîchissement de la jauge de conflits |
| `TRACING_ENABLED` | `false` | Active Micrometer Tracing et l’export OTLP |
| `TRACING_SAMPLING_PROBABILITY` | `0.1` | Proportion de traces conservées |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://localhost:4318/v1/traces` | Collecteur OTLP/HTTP |
| `PROMETHEUS_RETENTION` | `15d` | Rétention TSDB Prometheus |

Le profil dev active les traces à 100 % et les journaux lisibles. Le profil prod utilise des journaux JSON, désactive Swagger et échantillonne les traces à 10 % par défaut.

## Documentation détaillée

- [Architecture](../architecture/observability-architecture.md)
- [Catalogue des métriques](../observability/metrics-catalog.md)
- [Requêtes PromQL](../observability/promql-guide.md)
- [Tableaux de bord Grafana](../observability/grafana.md)
- [Journalisation structurée](../observability/structured-logging.md)
- [Traces distribuées](../observability/distributed-tracing.md)
- [Alertes et runbooks](../observability/alerting.md)
- [SLI et SLO](../observability/sli-slo.md)
- [Cardinalité](../observability/metric-cardinality.md)
- [Sécurité de l’observabilité](../security/observability-security.md)