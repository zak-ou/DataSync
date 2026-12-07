# Architecture de l’observabilité

## Vue d’ensemble

```text
Client HTTP
  │  X-Request-ID / traceparent
  ▼
CorrelationIdFilter ──► MDC requestId
  ▼
Spring Security ──► ScrapeTokenFilter ──► /actuator/prometheus
  │                 ApplicationCredentialFilter ──► JWT ou credential applicatif
  ▼
Controllers Push/Pull/conflits
  │  Observation Micrometer (@Observed)
  ▼
Services métier ──► compteurs après commit ──► MeterRegistry
  │                                           │
  └──────────────► PostgreSQL                 ├─► /actuator/prometheus ──► Prometheus ──► Grafana
                                              └─► OTLP/HTTP ──► Jaeger
```

## Composants

| Composant | Responsabilité |
|---|---|
| `CorrelationIdFilter` | Valide ou génère `X-Request-ID`, l’ajoute au MDC et à la réponse |
| `ScrapeTokenFilter` | Autorise uniquement le scrape Prometheus avec le jeton d’infrastructure |
| `SecurityResponseMetricsFilter` | Compte les réponses 403 et 429 après la chaîne de sécurité |
| `ObservabilityConfiguration` | Active la planification et l’aspect `@Observed` |
| `PushMetrics`, `PullMetrics` | Débit, latence, taille et requêtes en cours |
| `IdempotencyMetrics` | Rejeux, nouvelles réservations et empreintes incompatibles |
| `ChangeLogMetrics` | Événements validés, latence d’ajout et de curseur |
| `ConflictMetrics` | Détections, résolutions, rejets et jauge de conflits en attente |
| `SecurityMetrics` | Authentifications, refus, limiteur et révocations |
| `ConflictPendingGauge` | Rafraîchit la jauge depuis PostgreSQL à intervalle borné |
| `AfterCommit` | Diffère les compteurs de mutation après le commit réel |

## Cycle de vie d’une mesure

1. Le filtre corrèle la requête et Spring Security l’autorise.
2. Le contrôleur appelle le service ; l’observation Micrometer démarre.
3. La transaction métier valide ou annule ses écritures.
4. `AfterCommit` publie les compteurs de mutation uniquement après un commit.
5. Le timer et les compteurs sont exposés au prochain scrape.
6. Si l’échantillonnage de trace retient la requête, les spans sont envoyés à OTLP.

## Isolation des pannes

Les mises à jour de métriques sont des effets de bord. `AfterCommit` intercepte toute `RuntimeException`, écrit un avertissement borné et ne propage pas l’erreur. L’indisponibilité de Prometheus, Grafana ou Jaeger n’intervient jamais dans une transaction de synchronisation. Le scrape timeout côté Prometheus ne bloque pas les requêtes clientes.

## Décisions

- **Métriques au niveau serveur** : le endpoint est global, car Prometheus n’est pas un tenant. Le jeton d’infrastructure remplace les JWT et clés API.
- **Pas de tags métier** : les identifiants sont interdits dans les noms et tags de métriques ; voir [cardinalité](../observability/metric-cardinality.md).
- **Jauge de conflits** : la base est interrogée par une tâche planifiée, jamais pendant un scrape.
- **Traces optionnelles** : l’export OTLP est désactivé par défaut en test et activé en dev/prod.
- **Journaux JSON** : le profil prod utilise Logstash Encoder pour rester compatible avec un collecteur de logs.

Voir aussi la [décision ADR-018](decisions.md).