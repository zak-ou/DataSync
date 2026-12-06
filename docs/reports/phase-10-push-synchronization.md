# Phase 10 · Synchronisation Push

Le point d’entrée est `POST /api/v1/projects/{projectId}/sync/push`. Il accepte un appareil du projet et un lot ordonné de mutations. Chaque opération possède un résultat. Le pipeline vérifie le propriétaire, l’appareil, la collection et la portée du document.

## Fichiers et packages

| Emplacement | Changements |
|---|---|
| sync.controller | PushController et PushRequestReader |
| sync.dto | PushRequest, PushOperationRequest, PushResponse et PushOperationResult |
| sync.enums | PushResultStatus et SyncErrorCode |
| sync.config et sync.validation | SyncProperties et PushOperationValidator |
| sync.service | PushSynchronizationService, SyncOperationProcessor et SyncOperationRecordingService |
| Classes existantes | SyncOperation, DeviceRepository, DeviceResponse et SecurityConfig |
| Configuration | application.yml configure la confidentialité des détails JDBC |
| Tests | PushIntegrationTest, PushRequestReaderTest, PushOperationValidatorTest, PushSynchronizationServiceTest et SyncOperationProcessorTest |
| Documentation | Guides Push, API, transactions, lots, autorisation et tests, requêtes HTTP, ADR-011, README et roadmap |

## Décisions

CREATE conserve l’UUID client et la version initiale 0. UPDATE remplace intégralement data après le contrôle de baseVersion. DELETE produit un tombstone en conservant la ligne. Le flush et le commit précèdent le résultat APPLIED.

La transaction de chaque opération réserve l’UUID, applique la mutation et finalise SyncOperation. La clé primaire arbitre deux réservations concurrentes. L’audit d’un conflit ou rejet représentable est écrit après rollback. Les erreurs techniques restent distinctes. Les entrées invalides avant réservation et les collections inaccessibles ne produisent pas de ligne d’audit définitive.

Les versions actuelles retournées lors d’un conflit proviennent d’une relecture autorisée dans une nouvelle transaction. Un UUID d’opération déjà utilisé produit DUPLICATE_OPERATION sans restitution du résultat initial. La première entrée valide d’un lot occupe la place de son document et les suivantes reçoivent REPEATED_DOCUMENT. Le champ lastSyncAt enregistre la date du dernier échange traité. Sa mise à jour monotone est tentée après le traitement.

Les limites par défaut sont de 50 opérations, 2 Mio pour le corps, 256 Kio par document et 32 niveaux de conteneurs. Les contrôles sont indépendants. Spring Security ouvre uniquement le POST Push pour cette phase. Le propriétaire est vérifié même pour ADMIN.

## Scénarios

Dix tests unitaires couvrent la lecture bornée sans Content-Length, l’enveloppe, la validation par type, les résultats ordonnés, l’échec technique, l’indisponibilité et l’échec du suivi de l’appareil. Dix tests HTTP sur PostgreSQL couvrent les trois mutations, l’ordre et la réussite partielle, les contraintes de données, les accès, les doublons, les courses et la sécurité JWT.

Les courses sont synchronisées par des verrous PostgreSQL. Une erreur de finalisation introduite par une contrainte temporaire annule l’écriture documentaire et sa réservation. Les deux opérations voisines réussissent. Aucune migration Flyway n’a été modifiée.

## Vérifications locales

| Commande | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation Java 21 réussie |
| `.\mvnw.cmd -B -ntp "-Dtest=PushIntegrationTest" test` | 10 tests Push réussis |
| `.\mvnw.cmd -B -ntp test` | 123 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 123 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 disponible |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Profil dev démarré sur 127.0.0.1:8085 avec une base isolée et une clé JWT de session |
| `curl.exe` et `Invoke-WebRequest` | Actuator UP, opérations nominales et lot mixte HTTP 200, tombstone masqué par 404, appel anonyme 401, Swagger et OpenAPI 200 avec exemples |
| `psql` et `EXPLAIN` | Quatre lignes APPLIED et une CONFLICT après le parcours. Le plan de référence utilise idx_sync_operations_project_status, avec filtrage de l’UUID |

Les ports 8080 à 8084 étaient occupés par les instances précédentes. Les SQL observés utilisent le projet pour l’autorisation des ressources, un INSERT de réservation et un UPDATE documentaire versionné. Le suivi de l’appareil n’écrit que last_sync_at. Les mesures sur une base de vérification ne dimensionnent pas un environnement de production.

## Suite

Le rejeu du résultat initial et la comparaison de la requête relèvent de la phase 11. Le journal reste réservé à la phase 12. Il faudra initialiser le journal des documents déjà présents avant d’activer Pull. Limiter cette version aux environnements contrôlés. Voir le [contrat HTTP](../api/push-sync-api.md) et la [stratégie transactionnelle](../architecture/sync-transaction-strategy.md).
