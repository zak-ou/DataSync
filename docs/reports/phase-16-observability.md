# Phase 16 · Monitoring et observabilité

## Implémentation

DataSync expose désormais un état de santé, des métriques métier, des traces OTLP et des journaux corrélés. Le profil Compose `observability` fournit Prometheus, Grafana, Alertmanager et Jaeger.

- **Actuator** — `health`, `liveness`, `readiness`, `info` et `prometheus`. Les détails de santé restent masqués. Le scrape exige un jeton d’infrastructure dédié.
- **Métriques Micrometer** — compteurs, timers, jauges et résumés pour Push, Pull, idempotence, ChangeLog, conflits, authentification et autorisation. Les noms et tags sont documentés dans le [catalogue](../observability/metrics-catalog.md).
- **Transactions** — les compteurs de mutation utilisent `AfterCommit`. Un rollback ou un rejeu ne gonfle pas les nouvelles opérations. Une erreur d’observabilité est absorbée.
- **Corrélation** — `CorrelationIdFilter` accepte un `X-Request-ID` borné ou génère un UUID, l’ajoute au MDC et à la réponse. Le profil prod écrit des journaux JSON Logstash.
- **Traces** — Micrometer Tracing, pont OpenTelemetry et export OTLP/HTTP. Les observations couvrent Push, Pull, les opérations, l’idempotence, le journal et les conflits. L’échantillonnage est configurable.
- **Prometheus** — scrape authentifié toutes les 15 secondes, rétention configurable et neuf alertes. `promtool` valide la configuration et les règles.
- **Grafana** — source Prometheus et six tableaux de bord provisionnés en lecture seule : vue générale, synchronisation, performance API, conflits, runtime et sécurité.
- **Alertmanager** — regroupement, répétition et inhibition critique/avertissement. Le récepteur local reste volontairement sans notification externe.
- **Documentation** — architecture, exploitation, PromQL, SLO, cardinalité, sécurité, scénarios de test et runbooks d’incident.

## Choix techniques

Le endpoint Prometheus est global, car Prometheus n’est pas un tenant. Un jeton bearer d’infrastructure est comparé par empreinte SHA-256 à temps constant. Après validation, l’en-tête est masqué au filtre JWT aval : le jeton de scrape n’est jamais interprété comme un JWT. Un secret absent ferme l’endpoint.

Les tags restent bornés à des énumérations, méthodes HTTP, statuts et templates de route. Aucun UUID, courriel, jeton ou adresse IP applicative n’est exporté. La jauge de conflits est rafraîchie par une tâche planifiée pour qu’un scrape ne déclenche pas de requête PostgreSQL.

Les métriques de mutation sont publiées après commit. Les timers HTTP exposent des buckets SLO et le registre Prometheus reste le registre de production. Les tests d’intégration activent explicitement l’export Micrometer, sinon Spring Boot le désactive dans les tests.

## Infrastructure

```text
infra/observability/
├── prometheus/prometheus.yml et rules/datasync-alerts.yml
├── alertmanager/alertmanager.yml
└── grafana/provisioning et dashboards/*.json
```

Compose ajoute un service d’initialisation du secret, Prometheus, Alertmanager, Grafana et Jaeger. Les ports sont liés à `127.0.0.1`. Prometheus joint le serveur hôte via `host.docker.internal:8080` et `host-gateway` sous Linux.

## Vérifications

| Vérification | Résultat |
|---|---|
| `mvnw.cmd -B -ntp clean verify` | `BUILD SUCCESS` en 6 min 43 s, 185 tests, 0 échec |
| Tests ciblés observabilité | 26 tests : intégration 5, filtres 6, métriques 15 |
| `docker compose config --quiet` | Configuration Compose valide |
| `promtool check config` | Configuration Prometheus valide, 9 règles |
| `amtool check-config` | Configuration Alertmanager valide, 1 récepteur |
| Dashboards JSON | Six fichiers parsés sans erreur |
| Endpoints de santé | `health`, `liveness` et `readiness` répondent 200 |
| Autorisation du scrape | 401 sans jeton, avec un jeton erroné et avec un JWT de tenant ; 200 avec le jeton d’infrastructure |
| Charge utile | 180 familles de métriques, aucun jeton, secret JWT, URL JDBC ni UUID dans le scrape |
| Corrélation | `X-Request-ID` renvoyé tel quel et présent dans la ligne de Push (`requestId`, `traceId`, `spanId`) |
| Journaux prod | Une ligne JSON par événement ; 10 clés dont `service`, `requestId`, `traceId` et `spanId` |
| Prometheus | Cible `datasync-server` `UP`, scrape authentifié toutes les 15 s |
| Grafana | Source `datasync-prometheus` et six tableaux de bord provisionnés |
| Requêtes Grafana | 46 requêtes de panneaux exécutées, 46 réponses non vides |
| Jaeger | Traces reçues pour le service `datasync-server` |
| Idempotence | Un rejeu incrémente `datasync_idempotency_replays_total` sans toucher `datasync_changelog_events_total` |

## Limites

- Jaeger All-in-One conserve les traces en mémoire et ne convient pas à la production.
- Alertmanager n’envoie aucune notification externe par défaut ; un récepteur doit être configuré.
- Les traces ne couvrent pas les requêtes JDBC sans instrumentation supplémentaire.
- Le jeton de scrape est statique et sa rotation nécessite le redémarrage du serveur et de Prometheus.
- Prometheus est mono-instance et son stockage local n’est pas haute disponibilité.
- Le bucket SLO et les seuils d’alerte restent des valeurs de référence à valider en charge.

## Suites

La phase 17 pourra compléter les tests avancés, la documentation d’exploitation et les scénarios de charge. La phase 18 préparera l’intégration continue, la construction d’image et le déploiement de la pile d’observabilité.
