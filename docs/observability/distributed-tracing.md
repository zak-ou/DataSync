# Traces distribuées

DataSync utilise Micrometer Tracing avec le pont OpenTelemetry et un export OTLP/HTTP. Une trace relie les spans d’une requête HTTP, du traitement Push/Pull et des résolutions de conflit.

## Activation

```yaml
management:
  tracing:
    enabled: ${TRACING_ENABLED:false}
    sampling:
      probability: ${TRACING_SAMPLING_PROBABILITY:0.1}
  otlp:
    tracing:
      endpoint: ${OTEL_EXPORTER_OTLP_ENDPOINT:http://localhost:4318/v1/traces}
```

- Tests : désactivé.
- Dev : activé avec un échantillonnage de 100 %.
- Prod : activé avec 10 % par défaut, à ajuster selon le budget.

Le endpoint OTLP doit être joignable depuis la JVM. Dans Compose, Jaeger écoute sur `localhost:4318` côté hôte. Si le serveur tourne dans un conteneur, utiliser le nom du service Jaeger.

## Spans

| Nom d’observation | Opération |
|---|---|
| `datasync.sync.push` | Traitement d’un lot Push |
| `datasync.sync.pull` | Traitement d’une requête Pull |
| `datasync.sync.operation.process` | Traitement d’une opération |
| `datasync.idempotency.claim` | Réservation ou recherche idempotente |
| `datasync.changelog.append` | Ajout au journal |
| `datasync.cursor.allocate` | Allocation d’un curseur |
| `datasync.conflict.resolve` | Résolution automatique |
| `datasync.conflict.manual.resolve` | Résolution manuelle |
| `datasync.conflict.dismiss` | Rejet manuel |

L’aspect `ObservedAspect` crée les observations. Les spans HTTP sont produits par l’instrumentation Spring. Le `traceId` et le `spanId` sont ajoutés au MDC par Micrometer.

## Corrélation avec les logs

`X-Request-ID` est propre à la requête HTTP et `traceId` est propre à une trace distribuée. Les deux apparaissent dans les logs. Un `requestId` peut couvrir une requête non échantillonnée ; un `traceId` n’existe que si l’échantillonnage retient la trace.

## Limites

L’application est un monolithe : les traces couvrent surtout les spans internes et l’instrumentation HTTP. Les appels JDBC ne sont pas instrumentés par défaut. Une architecture multi-services devra propager `traceparent` entre les appels et choisir un backend durable.
