# Catalogue des métriques

Tous les noms sont ceux exposés par Prometheus. Les tags listés sont les seuls tags métier autorisés. Les métriques HTTP, JVM, HikariCP et système sont fournies par Spring Boot et Micrometer.

## Synchronisation Push

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_sync_push_requests_total` | compteur | — | Lots Push entrés dans le traitement |
| `datasync_sync_push_duration_seconds` | timer | — | Durée d’un lot Push, buckets SLO |
| `datasync_sync_push_batch_size` | résumé | — | Nombre d’opérations par lot |
| `datasync_sync_push_request_size` | résumé | — | Taille du corps JSON en octets |
| `datasync_sync_push_inflight` | jauge | — | Lots Push en cours |
| `datasync_sync_push_operations_total` | compteur | `type`, `outcome`, `replayed` | Opérations traitées, y compris rejeux |

`type` vaut `CREATE`, `UPDATE`, `DELETE` ou `UNKNOWN`. `outcome` vaut `APPLIED`, `CONFLICT`, `REJECTED` ou `FAILED`. `replayed` vaut `true` ou `false`.

## Synchronisation Pull

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_sync_pull_requests_total` | compteur | — | Requêtes Pull traitées |
| `datasync_sync_pull_duration_seconds` | timer | — | Durée d’une requête Pull |
| `datasync_sync_pull_events_total` | compteur | — | Événements renvoyés |
| `datasync_sync_pull_batch_size` | résumé | — | Événements par page |
| `datasync_sync_pull_empty_responses_total` | compteur | — | Réponses sans événement |
| `datasync_sync_pull_inflight` | jauge | — | Requêtes Pull en cours |

## Idempotence

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_idempotency_replays_total` | compteur | — | Résultats durables rejoués sans mutation |
| `datasync_idempotency_new_operations_total` | compteur | — | Nouvelles réservations validées |
| `datasync_idempotency_fingerprint_mismatches_total` | compteur | — | UUID réutilisé avec une empreinte différente |
| `datasync_idempotency_claim_duration_seconds` | timer | — | Réservation ou recherche d’un résultat |

Un rejeu n’incrémente pas les compteurs de mutation. Le compteur de nouvelles opérations est lui aussi publié après commit.

## Journal des changements

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_changelog_events_total` | compteur | — | Entrées validées avec la mutation |
| `datasync_changelog_cursor_allocation_failures_total` | compteur | — | Allocations de curseur échouées |
| `datasync_changelog_append_duration_seconds` | timer | — | Ajout au journal et allocation |
| `datasync_changelog_cursor_allocation_duration_seconds` | timer | — | Durée d’allocation du curseur projet |

## Conflits

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_conflicts_pending` | jauge | — | Conflits PENDING, rafraîchis périodiquement |
| `datasync_conflicts_detected_total` | compteur | `conflict_type`, `strategy` | Conflits détectés |
| `datasync_conflicts_resolved_total` | compteur | `strategy`, `resolution_type`, `outcome` | Conflits résolus |
| `datasync_conflicts_dismissed_total` | compteur | — | Conflits ignorés par un opérateur |
| `datasync_conflicts_resolution_duration_seconds` | timer | `strategy`, `resolution_type` | Durée d’une résolution |

Les noms de stratégie et de type proviennent d’énumérations. Aucun identifiant de conflit, de projet ou de document n’est exporté.

## Sécurité

| Métrique Prometheus | Type | Tags | Signification |
|---|---|---|---|
| `datasync_security_authentication_attempts_total` | compteur | `principal_type`, `outcome` | Tentatives d’authentification |
| `datasync_security_authorization_denied_total` | compteur | — | Réponses 403 |
| `datasync_security_rate_limit_rejections_total` | compteur | — | Réponses 429 |
| `datasync_security_credentials_revoked_total` | compteur | `type` | Révocations de clés API ou credentials appareil |

`principal_type` vaut `PLATFORM_USER`, `SERVICE_ACCOUNT` ou `DEVICE`. `type` vaut `API_KEY` ou `DEVICE_CREDENTIAL`.

## HTTP et runtime

| Métrique Prometheus | Signification |
|---|---|
| `http_server_requests_seconds` | Latence HTTP par `uri`, `method`, `status`, `outcome` |
| `hikaricp_connections_active` | Connexions PostgreSQL actives |
| `hikaricp_connections_idle` | Connexions disponibles |
| `hikaricp_connections_pending` | Threads en attente d’une connexion |
| `hikaricp_connections_max` | Taille maximale du pool |
| `hikaricp_connections_acquire_seconds` | Temps d’acquisition d’une connexion |
| `jvm_memory_used_bytes` | Mémoire JVM par `area` et `id` |
| `jvm_gc_pause_seconds` | Pauses garbage collector |
| `process_cpu_usage` | CPU du processus, ratio 0–1 |
| `system_cpu_usage` | CPU système, ratio 0–1 |
| `disk_free_bytes` | Espace disque du chemin surveillé |
| `up` | Cible Prometheus joignable |

## Métriques à ne pas créer

Ne jamais ajouter un tag `tenant_id`, `organization_id`, `project_id`, `document_id`, `device_id`, `operation_id`, `conflict_id`, `user_id`, `email`, `token` ou `ip`. Ces valeurs sont sans limite de cardinalité et peuvent fuiter des données personnelles. Voir [cardinalité](metric-cardinality.md).
