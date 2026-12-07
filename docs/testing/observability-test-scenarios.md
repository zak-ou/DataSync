# Scénarios de test de l’observabilité

## Tests unitaires

| Classe | Scénarios couverts |
|---|---|
| `AfterCommitTest` | Action différée après commit, exécution immédiate hors transaction, erreur absorbée |
| `PushMetricsTest` | Compteur de requêtes, opérations par type/résultat/rejeu, taille et durée |
| `PullMetricsTest` | Requêtes, événements, pages vides, taille de page |
| `IdempotencyMetricsTest` | Rejeux, nouvelles opérations, empreintes incompatibles |
| `ChangeLogMetricsTest` | Événements validés, échecs de curseur, timers |
| `ConflictMetricsTest` | Détections, résolutions, rejets, jauge et tags |
| `SecurityMetricsTest` | Types de principal normalisés, succès/échec, refus, révocations |
| `CorrelationIdFilterTest` | ID fourni valide, invalide, multiple, absent, restauration du MDC |
| `ScrapeTokenFilterTest` | Jeton correct, absent, faux, vide, autre chemin, en-tête masqué |
| `SecurityResponseMetricsFilterTest` | 403, 429 et autres statuts |

Les tests unitaires utilisent `SimpleMeterRegistry`. Ils vérifient les noms Prometheus exacts et les tags, pas seulement le nombre d’objets Micrometer.

## Test d’intégration

`ObservabilityIntegrationTest` démarre le contexte avec PostgreSQL Testcontainers et le profil `test`. L’annotation `@AutoConfigureObservability(metrics = true, tracing = false)` est indispensable : par défaut, Spring Boot désactive l’export des métriques dans les tests.

| Scénario | Assertion |
|---|---|
| Registre de production | Le bean `MeterRegistry` est un `PrometheusMeterRegistry` |
| Santé | Liveness, readiness et health répondent 200 `UP` sans identité de tenant |
| Détails masqués | `$.components` est absent de la réponse health |
| Scrape sans jeton | 401 `OBSERVABILITY_UNAUTHORIZED` |
| Scrape avec faux jeton | 401 |
| Scrape avec jeton | 200 et catalogue Prometheus |
| Fuite de données | Aucun jeton, mot de passe JDBC, secret JWT ni UUID dans le scrape |
| Corrélation | Un `X-Request-ID` sûr est renvoyé ; un UUID est généré sinon |

## Scénarios manuels

1. **Prometheus** : la cible `datasync-server` est `UP`, aucune erreur d’autorisation.
2. **Grafana** : les six tableaux de bord sont présents et affichent des séries après un Push/Pull.
3. **Jaeger** : avec `TRACING_ENABLED=true`, une requête récente apparaît dans le service `datasync-server`.
4. **Alertes** : `promtool check config` retourne 9 règles valides.
5. **Rollback** : provoquer l’échec d’un Push conflictuel et vérifier que les compteurs de mutation n’augmentent pas.
6. **Redémarrage** : les compteurs Prometheus repartent de zéro, ce qui est normal pour un processus ; les données Prometheus conservent l’historique.

## Commandes

```powershell
cd datasync-server
.\mvnw.cmd -B -ntp -Dtest="com.datasync.observability.**" test
.\mvnw.cmd -B -ntp clean verify
```

Les tests d’intégration démarrent Docker. Vérifier Docker Desktop avant l’exécution et consulter le [guide Testcontainers](testcontainers-guide.md).

## Cas limites

- Jeton de scrape vide : l’endpoint doit rester fermé, pas de fallback anonyme.
- En-tête `Authorization` avec un espace final : le filtre trim avant comparaison, mais le jeton Prometheus ne doit pas en contenir.
- Plusieurs en-têtes `X-Request-ID` : un UUID est généré pour éviter l’ambiguïté.
- Aucun trafic : les requêtes PromQL utilisent `clamp_min` et les alertes de trafic absent distinguent l’inactivité d’une panne.
- Cardinalité : une nouvelle valeur libre dans un tag doit faire échouer la revue, même si les tests existants passent.
