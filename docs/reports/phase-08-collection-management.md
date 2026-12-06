# Phase 8 · Gestion des collections

Les propriétaires peuvent créer, lister et consulter les collections d’un projet. L’API utilise `POST` et `GET` sous `/api/v1/projects/{projectId}/collections` et `GET /{collectionId}` pour le détail. La création retourne 201 avec Location.

## Code et contrats

| Emplacement | Changements |
|---|---|
| collection.controller | SyncCollectionController, les trois routes et OpenAPI bearerAuth |
| collection.dto | CreateCollectionRequest et CollectionResponse |
| collection.mapper | SyncCollectionMapper |
| collection.service | SyncCollectionService et CollectionAccessService |
| Classes existantes modifiées | SyncCollection et SecurityConfig |
| Tests | CollectionIntegrationTest, SyncCollectionServiceTest, CollectionAccessServiceTest et adaptation de ProjectIntegrationTest |
| Documentation | Guides fonctionnel, d’architecture et d’autorisation, contrat et requêtes HTTP, ADR-009, README et roadmap |

Le nom respecte `^[a-z][a-z0-9_]{0,99}$` et reste stable. Les caractères sont validés tels que reçus. Le DTO accepte uniquement un nom textuel. Le projet est déterminé par le chemin et son propriétaire par le JWT. Le nom et le projet sont non modifiables dans le mapping JPA. Le serveur fournit l’UUID et relit les dates persistées au moment de la création.

ProjectAccessService contrôle le projet, puis CollectionAccessService filtre la collection par UUID et projet. Les utilisateurs ADMIN suivent la même règle. La pagination est limitée à 100 et triée par date de création puis UUID décroissants. Les lignes et les compteurs sont filtrés dans PostgreSQL.

Le service vérifie l’existence du nom, puis exécute saveAndFlush dans la transaction. PostgreSQL arbitre les courses via uk_collection_project_name. Seule une violation 23505 de cette contrainte devient 409. La transaction perdante est annulée. La validation du format est à l’entrée de l’API. Flyway V4 et les noms éventuellement hérités sont conservés.

## Scénarios

Neuf tests unitaires couvrent la validation du nom, le mapping, le filtrage, les projets et collections absents ou inaccessibles, la collision existante et le filtrage des erreurs SQL. Six tests d’intégration couvrent les JWT obtenus via login, les JWT absents ou invalides, les doublons, les créations concurrentes, la pagination, les associations inter-projets, le rôle ADMIN, les propriétés non modifiables et la stabilité de la liste des tables métier.

Pour le test concurrent, une transaction de coordination retient temporairement les deux insertions après leur vérification d’existence. PostgreSQL signale deux demandes d’écriture en attente. Après libération du verrou, le test obtient un 201, un 409 et une seule ligne. Le journal Hibernate confirme la violation de la contrainte attendue.

## Vérifications locales

| Commande exécutée | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation réussie sous Java 21 |
| `.\mvnw.cmd -B -ntp test` | 80 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 80 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 sain |
| `psql` sur la base de développement | 0 collection et 0 nom hors format avant l’implémentation |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Serveur dev démarré sur 127.0.0.1:8083, avec base dédiée et clé JWT de session |
| `curl.exe` et `Invoke-WebRequest` | Actuator UP, créations 201, liste et détail 200, doublon 409, nom invalide 400, mauvais projet 404, liste anonyme 401 |
| `Invoke-WebRequest` sur Swagger et OpenAPI | 200. Bearer présent sur les trois routes. Le schéma publie la regex et refuse les autres propriétés |
| `psql -c EXPLAIN` | Le plan utilise uk_collection_project_name pour le couple projet/nom et pour la liste filtrée |

Hibernate montre les paramètres projet/nom, la recherche par UUID/projet et la limite SQL de pagination. Les parcours observés n’ont chargé aucun document. Le plan de la base de vérification ne mesure pas la performance en production.

Le JDK temporaire manquait de fichiers. L’archive Corretto 21 a été réextraite dans un nouveau dossier pour les validations. Les ports 8080 à 8082 étaient occupés par les instances précédentes. L’assertion de route fermée de la phase 6 cible désormais une route de documents.

## Suite

La future API des documents pourra réutiliser CollectionAccessService dans sa transaction. Le SDK résoudra les noms dans le projet autorisé. Le renommage et la suppression nécessitent une politique de compatibilité et de conservation des données. Voir le [stockage générique](../architecture/generic-document-storage.md) et le [contrat des collections](../api/collections-api.md).
