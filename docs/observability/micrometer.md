# Micrometer

Micrometer sert de façade aux compteurs, timers, jauges et résumés de distribution. DataSync utilise le registre Prometheus en runtime et un registre simple dans les tests unitaires.

## Types utilisés

| Type | Usage DataSync | Exemple Prometheus |
|---|---|---|
| `Counter` | Nombre cumulé d’événements | `datasync_sync_push_requests_total` |
| `Timer` | Durée et distribution d’une opération | `datasync_sync_push_duration_seconds` |
| `Gauge` | Valeur instantanée | `datasync_sync_push_inflight` |
| `DistributionSummary` | Taille des lots ou des corps | `datasync_sync_push_batch_size_sum` |
| `Observation` | Span et timer pour les méthodes annotées | `datasync_sync_push_seconds` |

Les timers p95 reposent sur des buckets SLO explicites. Le timer Push utilise 50 ms, 100 ms, 250 ms, 500 ms, 1 s, 2 s et 5 s. Pull et les résolutions de conflit utilisent des buckets plus fins. Les buckets évitent de stocker chaque durée individuelle.

## Conventions de nommage

Micrometer publie les noms avec des points ; le registre Prometheus les transforme en underscores :

- `datasync.sync.push.duration` devient `datasync_sync_push_duration_seconds` ;
- un compteur reçoit le suffixe `_total` ;
- un timer expose `_bucket`, `_count` et `_sum` ;
- un résumé de distribution expose `_count` et `_sum` et des buckets s’ils sont configurés.

Ne pas modifier les noms sans mettre à jour le [catalogue](metrics-catalog.md), les requêtes PromQL et les tableaux de bord.

## Tags et cardinalité

Les tags sont fixés à partir d’énumérations, de méthodes HTTP, de statuts et de chemins de contrôleur. Les identifiants de tenant, projet, document, appareil ou opération sont interdits. Un tag inconnu est remplacé par `UNKNOWN` ou `PLATFORM_USER` plutôt que de recopier une valeur libre.

## Transactions

`AfterCommit.run(...)` enregistre une synchronisation de transaction. Le compteur n’est incrémenté qu’après le commit, jamais après un rollback. Hors transaction, l’action s’exécute immédiatement. Une erreur de registre est absorbée avec un log `WARN` borné.

## Tests

Les tests unitaires injectent `SimpleMeterRegistry` et vérifient les noms, tags et valeurs. Le test d’intégration active réellement l’export Micrometer avec `@AutoConfigureObservability(metrics = true)` : sans cette annotation, Spring Boot désactive les exports de métriques dans les tests et le endpoint Prometheus n’existe pas.
