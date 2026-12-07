# Jaeger

Jaeger All-in-One reçoit les spans OTLP et offre une interface de recherche locale. Il conserve les traces en mémoire et ne convient pas à la production.

## Démarrage

```sh
docker compose --profile observability up -d jaeger
```

Interface : `http://localhost:16686`. Les collecteurs OTLP sont exposés sur `4317` (gRPC) et `4318` (HTTP).

Le service Compose active `COLLECTOR_OTLP_ENABLED=true`. Le serveur Java doit pointer vers `http://localhost:4318/v1/traces` lorsqu’il tourne sur l’hôte.

## Rechercher une trace

1. Sélectionner le service `datasync-server`.
2. Choisir une plage couvrant une requête récente.
3. Filtrer éventuellement par durée minimale ou par nom d’opération.
4. Ouvrir la trace et vérifier les spans `datasync.sync.push`, `datasync.sync.operation.process` ou `datasync.conflict.resolve`.

Un span absent peut signifier que l’échantillonnage n’a pas retenu la requête, que l’endpoint OTLP est injoignable ou que l’aspect n’est pas actif. Vérifier les logs de démarrage et l’exporteur OTLP.

## Diagnostic

| Symptôme | Vérification |
|---|---|
| Aucun service dans Jaeger | `TRACING_ENABLED=true`, endpoint OTLP et réseau |
| Traces partielles | Échantillonnage probabiliste ; augmenter temporairement en dev |
| Erreur d’export | Jaeger démarré, port 4318 accessible, pas de proxy bloquant |
| Mémoire saturée | Jaeger All-in-One garde tout en mémoire ; redémarrer ou passer à un backend durable |

## Production

Remplacer All-in-One par un collecteur OpenTelemetry, un backend Jaeger distribué ou un service managé. Configurer une rétention, un échantillonnage par route et une protection d’accès à l’interface. Ne jamais exposer Jaeger publiquement sans authentification.
