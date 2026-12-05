# Phase 2 · Modélisation des données

Le backend dispose de sept entités JPA et quatre enums. Le modèle compile en Java 21 et ses cinq tests unitaires réussissent. La base locale conserve uniquement la table technique de Flyway.

## Fichiers et packages

Sources créées sous `datasync-server/src/main/java/com/datasync/` (un fichier Java par classe ou enum).

| Package | Fichiers |
|---|---|
| common.entity | AuditableEntity |
| user.entity / user.enums | User / UserRole |
| project.entity | Project |
| device.entity / device.enums | Device / DevicePlatform |
| collection.entity | SyncCollection |
| document.entity | Document |
| sync.entity / sync.enums | SyncOperation, ChangeLog / OperationType, OperationStatus |

Le test créé est `src/test/java/com/datasync/common/entity/DataModelTests.java` dans le module serveur. La documentation créée comprend ce rapport, le [diagramme de classes](../architecture/class-diagram.md), le [diagramme relationnel](../database/erd.md), le [dictionnaire](../database/data-dictionary.md) et les [sept décisions architecturales](../architecture/decisions.md). Le README et la roadmap ont été actualisés.

## Relations et choix de mapping

Chaque enfant référence exactement un parent par association, sans cascade. Chaque parent peut avoir de zéro à plusieurs enfants.

| Parent | Enfants et rôle |
|---|---|
| User | Project.owner, Device.registeredBy |
| Project | Device.project, SyncCollection.project, ChangeLog.project |
| SyncCollection | Document.collection, SyncOperation.collection, ChangeLog.collection |
| Device | SyncOperation.device |

Les documents et opérations conservent leurs UUID client. Hibernate attribue les cinq autres UUID. L’audit utilise les callbacks JPA et l’horloge serveur. Le document porte une version optimiste et un indicateur de suppression logique. Le journal conserve la version résultante et un curseur distinct par projet. Les enums utilisent des libellés texte de longueur 16, suffisante pour les valeurs prévues. Le code d’erreur réserve 64 caractères pour un identifiant symbolique. Les trois propriétés JSON utilisent le mapping JSON Hibernate vers JSONB.

## Vérifications exécutées

Avant modification, le dépôt était propre. Le rapport Surefire de phase 1 comptait un test réussi, `docker compose ps` indiquait un conteneur sain sur 5433 et `curl.exe -fsS http://localhost:8080/actuator/health` renvoyait UP pour le processus de phase 1.

Commandes Maven exécutées depuis le module avec le wrapper Windows, les options `-B -ntp`, le JDK 21 et les variables de la base locale.

| Commande | Résultat observé |
|---|---|
| `.\mvnw.cmd clean compile` | Compilation des sources réussie |
| `.\mvnw.cmd test-compile` | Compilation des deux classes de test réussie |
| `.\mvnw.cmd "-Dtest=DataModelTests" test` | 5 réussites, 0 échec, 0 erreur, 0 ignoré. Construction et relations en mémoire, valeurs initiales, JSON, snapshot immuable et callbacks d’audit |
| `.\mvnw.cmd "-Dtest=DataSyncApplicationTests" test` | 1 erreur au chargement du contexte. Flyway atteint PostgreSQL 17.12. Hibernate signale `Schema-validation: missing table [change_log]` |

La consultation de `pg_tables` via `docker compose exec -T postgres psql` confirme que seul `flyway_schema_history` existe dans le schéma public. Le démarrage complet du serveur de phase 2 est bloqué au contrôle du schéma. Les tests de persistance JSONB, des clés étrangères, des contraintes SQL et des écritures concurrentes restent à réaliser sur le futur schéma.

## Contraintes pour la phase 3

- Créer les sept tables, leurs types, clés, contraintes de nullabilité et longueurs selon le dictionnaire. Garantir les unicités de l’email, du nom de collection par projet et du curseur par projet.
- Garantir la cohérence du projet pour appareil/collection dans les opérations et projet/collection dans le journal. Préserver les références logiques document_id pour autoriser CREATE avant insertion.
- Définir les contraintes conditionnelles du payload et des versions selon le type et le statut. Aligner les valeurs initiales avec celles du modèle.
- Préparer l’allocation transactionnelle du curseur par projet et les index de lecture. Les futurs tests de persistance devront vérifier notamment la version initiale et le comportement lors de deux mises à jour concurrentes.
