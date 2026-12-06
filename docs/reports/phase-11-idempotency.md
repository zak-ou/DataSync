# Phase 11 · Idempotence du Push

Le Push rejoue les résultats définitifs de CREATE, UPDATE et DELETE, y compris les conflits et rejets persistables. Une réponse perdue peut être récupérée en renvoyant l'UUID et le contenu d'origine. Le résultat conserve les versions enregistrées lors du traitement et le lot compte ses replays séparément des totaux métier.

## Architecture et migration

- `CanonicalJsonSerializer` trie les objets dans le JSON UTF-8 et normalise les nombres en précision exacte. `OperationFingerprintService` calcule le SHA-256 versionné sur l'opération et ses identifiants de périmètre. `IdempotencyService` compare l'empreinte et restitue le résultat. `IdempotencyProperties` borne l'attente de réservation. [Empreinte](../architecture/request-fingerprinting.md).
- `SyncOperationRecordingService` autorise et réserve l'UUID, et `SyncOperationProcessor` pilote les transactions indépendantes. La réservation, la mutation et la finalisation partagent le même commit. Une collision sur la clé primaire entraîne un rollback avant la relecture. Un conflit ou rejet représentable est enregistré dans une transaction fraîche après rollback. [Transactions et concurrence](../architecture/concurrent-duplicate-prevention.md).
- V8 ajoute à `sync_operations` l'empreinte, la version de son format et la version de conflit. `SyncOperation` porte ces colonnes. Les migrations précédentes et les lignes historiques sont conservées. Sans empreinte, une ligne finale garde sa réservation et renvoie `LEGACY_OPERATION_RESULT_UNAVAILABLE`. Une ligne PENDING héritée renvoie `OPERATION_IN_PROGRESS`.
- `PushSynchronizationService` contrôle les replays avant la règle du document unique dans le lot. `PushOperationResult`, `PushResponse`, `SyncErrorCode`, `PushOperationRequest` et `PushController` exposent le contrat mis à jour. [API et erreurs](../api/push-sync-api.md).
- Le JWT et l'accès au projet, à l'appareil et à la collection sont contrôlés avant la restitution. Une collision hors périmètre donne `IDEMPOTENCY_KEY_REUSED`. Les échecs techniques entièrement annulés et les attentes expirées autorisent une nouvelle tentative avec le même UUID. [Autorisation](../security/idempotency-authorization.md) et [retry](../architecture/retry-semantics.md).

## Vérifications

Les tests unitaires couvrent la canonicalisation, l'empreinte, la décision de rejeu et l'agrégation. Les tests PostgreSQL 17 sous Testcontainers mettent deux transactions réellement en concurrence. Ils testent aussi le délai de réservation, le rollback de la mutation si la finalisation échoue, l'ancien schéma, le rejeu hors périmètre et les résultats persistés malgré les évolutions du document. [Scénarios](../testing/idempotency-test-scenarios.md).

Le premier passage Maven a détecté un nom de colonne erroné dans la fixture SQL des opérations historiques. La fixture utilise maintenant `type` et renseigne `created_at`, conformément à V6.

Le premier essai de redémarrage a retrouvé le port 8086 encore occupé. Le second s'est terminé après arrêt du processus applicatif de l'essai et vérification de la libération du port.

| Commande exécutée | Résultat |
|---|---|
| `mvnw.cmd -B -ntp clean compile` | Compilation réussie sous Java 21 |
| `mvnw.cmd -B -ntp test` | 133 tests exécutés et réussis, 0 échec, 0 erreur, 0 ignoré |
| `mvnw.cmd -B -ntp clean verify` | 133 tests exécutés et réussis, 0 échec, 0 erreur, 0 ignoré. JAR Spring Boot produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 disponible et sain |
| `pg_dump` et `pg_restore` dans le service PostgreSQL | Copie de la base de démonstration V7 avec 5 résultats historiques |
| `mvnw.cmd -B -ntp spring-boot:run`, profil dev, puis redémarrage | Flyway V8 appliquée, les 5 lignes historiques conservées, Actuator `UP` au démarrage et après redémarrage |
| `Invoke-RestMethod` et `Invoke-WebRequest` | Swagger et OpenAPI accessibles. Quatre replays après redémarrage avec les versions initiales 0, 1, 1 et 2. Contenu modifié rejeté avec `IDEMPOTENCY_KEY_REUSED` |

## Limites et préparation du ChangeLog

La base garde les réservations tant que leurs lignes sont conservées. La garantie couvre les opérations reçues et validées par le serveur. Le client peut encore perdre une réponse et doit conserver l'UUID d'origine jusqu'à l'acquittement. Les lignes historiques incomplètes peuvent demander une réconciliation manuelle.

Le Push reste destiné au développement contrôlé. En phase 12, la transaction d'une mutation effective pourra ajouter son entrée de ChangeLog avec son curseur avant le commit. Les replays empruntent déjà un chemin qui évite l'appel à la mutation.
