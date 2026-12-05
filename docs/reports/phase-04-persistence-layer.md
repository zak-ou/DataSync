# Phase 4 · Repositories et persistance

Les sept entités disposent d’un repository Spring Data JPA avec identifiant UUID. Les tests utilisent PostgreSQL 17.12 et les migrations V1 à V7 sur des bases éphémères. La compilation cible Java 21.

## Code et dépendances

Sous `com.datasync`, les nouveaux packages `user.repository`, `project.repository`, `device.repository`, `collection.repository` et `document.repository` contiennent respectivement UserRepository, ProjectRepository, DeviceRepository, SyncCollectionRepository et DocumentRepository. Le package `sync.repository` contient SyncOperationRepository et ChangeLogRepository. Le [catalogue des méthodes](../architecture/persistence-layer.md) donne les 23 recherches déclarées et les conventions de pagination.

Le POM ajoute trois dépendances de test gérées par Spring Boot 3.5.16, spring-boot-testcontainers, junit-jupiter et postgresql (ces deux derniers du groupe org.testcontainers, en version 1.21.4). Le support de test contient PostgresTestConfiguration, RepositoryTest et TestDataFactory. Les huit nouvelles classes de test suivent les packages des repositories. Le test de contexte DataSyncApplicationTests démarre aussi un serveur HTTP sur un port disponible.

Document expose les écritures de data et deleted. Hibernate possède la version. SyncOperation implémente Persistable pour que save demande une insertion sur une nouvelle opération avec UUID client, y compris en présence d’un doublon. L’exception de clé primaire est observée au flush. Cette distinction évite qu’un merge écrase silencieusement une opération déjà reçue.

Le README et la procédure SQL de phase 3 distinguent désormais les bases temporaires Maven de la base explicitement ciblée par le script SQL. Les nouveaux guides couvrent la [configuration Testcontainers](../testing/testcontainers-guide.md), les [scénarios par classe](../testing/persistence-test-scenarios.md) et les requêtes observées.

## Résultats observés

| Commande exécutée depuis datasync-server | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation réussie |
| `.\mvnw.cmd -B -ntp test` | 24 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 24 tests réussis sur une nouvelle exécution, JAR exécutable produit |

- Deux structures JSONB ont été relues après vidage du contexte Hibernate. PostgreSQL rejette le scalaire JSON. Le tombstone reste consultable en version 1 et disparaît de la liste active.
- Les deux transactions de modification ont lu la version 0. La première a validé son écriture. La seconde a reçu OptimisticLockException. Une transaction indépendante a retrouvé uniquement la valeur validée.
- Une exception après deux écritures et un flush entraîne le rollback des deux lignes. Les contraintes nommées ont rejeté les doublons et les rattachements inter-projets testés.
- La lecture du journal s’effectue par projet, dans l’ordre croissant et avec curseur exclusif. Le lot suivant repart de la première page après le dernier curseur lu.
- Les tests utilisent un conteneur pour le contexte JPA partagé et un autre pour le contexte HTTP. Flyway applique le schéma, Hibernate le valide, et Actuator répond HTTP 200 avec le statut UP.

La première exécution a révélé une erreur d’analyse Hibernate sur la forme abrégée de trim appliquée à un paramètre. La forme JPQL explicite `trim(both from :email)` est validée par des recherches utilisant des espaces et des majuscules.

Les résultats mesurent le comportement sur des fixtures. L’autorisation des accès, le traitement idempotent et l’allocation concurrente des curseurs appartiennent aux fonctionnalités ultérieures. La prochaine phase prévue concerne l’authentification et la sécurité.
