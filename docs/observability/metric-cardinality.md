# Cardinalité des métriques

Chaque combinaison de tags crée une série temporelle. Une valeur non bornée peut faire exploser la mémoire Prometheus, ralentir les requêtes et exposer des données personnelles.

## Règle absolue

Un tag de métrique doit provenir d’une énumération, d’un template de route, d’une méthode HTTP ou d’un statut. Une valeur fournie par l’utilisateur n’est jamais un tag.

## Tags autorisés

| Tag | Valeurs bornées |
|---|---|
| `type` | `CREATE`, `UPDATE`, `DELETE`, `UNKNOWN` |
| `outcome` | `APPLIED`, `CONFLICT`, `REJECTED`, `FAILED`, `SUCCESS`, `FAILURE` |
| `replayed` | `true`, `false` |
| `principal_type` | `PLATFORM_USER`, `SERVICE_ACCOUNT`, `DEVICE` |
| `strategy` | Énumération `ResolutionStrategy` |
| `conflict_type` | Énumération `ConflictType` |
| `resolution_type` | Valeur contrôlée par le service |
| `method` | Méthodes HTTP connues |
| `status` | Codes HTTP numériques |
| `uri` | Template de contrôleur Spring, sans paramètre brut |
| `pool` | Nom fixe du pool Hikari |
| `area`, `id` | Tags JVM fournis par Micrometer |

## Tags interdits

- `tenant_id`, `organization_id`, `project_id` ;
- `document_id`, `operation_id`, `device_id`, `conflict_id` ;
- `user_id`, `email`, `ip`, `user_agent` ;
- `token`, `api_key`, `jwt`, `authorization` ;
- message d’exception, chemin de fichier ou contenu JSON.

## Normalisation

`PushMetrics.operation` remplace un type inconnu par `UNKNOWN`. `SecurityMetrics` remplace un principal inconnu par `PLATFORM_USER`. `ConflictMetrics` utilise `name()` d’énumérations. Ces normalisations doivent rester en place : ne pas accepter directement la chaîne d’un client.

## Vérification

Le test d’intégration scrape le endpoint Prometheus et vérifie l’absence d’UUID et de secrets configurés dans le corps. En revue, rechercher :

```sh
grep -R "counter(.*tenant\|counter(.*project\|tag(.*email" datasync-server/src/main/java
```

Une nouvelle métrique doit documenter ses tags dans le [catalogue](metrics-catalog.md). Si un besoin d’analyse par tenant apparaît, utiliser les logs ou les traces avec contrôle d’accès, pas Prometheus.
