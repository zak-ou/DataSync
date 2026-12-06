# Phase 9 · Gestion des documents JSONB

L’API expose la liste et le détail des documents actifs sous `/api/v1/projects/{projectId}/collections/{collectionId}/documents`. Les écritures internes offrent la création, le remplacement complet de data et la suppression logique dans la transaction de l’appelant.

## Fichiers et packages

| Emplacement | Changements |
|---|---|
| document.controller | DocumentController et ses deux routes GET |
| document.dto et document.mapper | DocumentResponse et DocumentMapper |
| document.service | DocumentQueryService, DocumentAccessService et DocumentMutationService |
| document.validation | DocumentDataValidator, DocumentLimits, JsonbMappingConfiguration |
| document.exception | InvalidDocumentException et exceptions pour UUID dupliqué, version obsolète, document absent ou supprimé |
| Classes existantes modifiées | Document, DocumentRepository, SecurityConfig et assertion de route fermée dans ProjectIntegrationTest |
| Tests | DocumentIntegrationTest, DocumentDataValidatorTest, DocumentMutationServiceTest, DocumentQueryServiceTest, DocumentAccessServiceTest et DocumentMapperTest |
| Documentation | Guides fonctionnel, JSONB, versionnement, tombstones, mutations et autorisation, contrat et requêtes HTTP, ADR-010, README et roadmap |

## Décisions

Le serveur conserve l’UUID reçu. Spring Data JPA reconnaît une nouvelle entité grâce à sa version Long nulle. Il effectue un INSERT. La vérification interne d’existence évite une collision dans un contexte de persistance déjà peuplé. PostgreSQL arbitre les courses avec pk_documents. Le conflit reste uniforme quel que soit le projet de l’UUID.

Les métadonnées restent distinctes de data. La validation impose un objet JSON à la racine, 256 Kio en UTF-8 compact et 32 niveaux de conteneurs par défaut. Les paramètres sont configurables. Jackson relit les décimales JSONB avec BigDecimal. Les lectures paginées sont limitées à 50, triées par date et UUID décroissants. Les migrations existantes couvrent le schéma.

Les mutations vérifient baseVersion puis laissent Hibernate gérer la version. Un remplacement équivalent conserve la version. Les tombstones conservent leur contenu et leur UUID et disparaissent des lectures publiques et des compteurs. La rétention de ces données doit être définie avant un usage opérationnel.

Le JWT du propriétaire, le projet, la collection et l’UUID du document déterminent l’accès. L’isolation des collections s’applique aussi aux projets d’un même compte. Le rôle ADMIN suit la règle de propriété. Les futurs clients de synchronisation exigeront une politique d’autorisation propre.

## Scénarios

Les treize tests unitaires nouveaux couvrent validation, limites exactes, copie JSON, identifiants, version de référence, mutations et recherches filtrées. Les dix tests d’intégration couvrent PostgreSQL et la vraie chaîne JWT, les UUID assignés, JSONB imbriqué et décimal, les collisions entre projets, les créations concurrentes, une écriture optimiste obsolète, les versions inchangées, les tombstones, le rollback englobant, les pages et l’isolation des chemins. Le test négatif SQL contourne le validateur et vérifie la contrainte d’objet. Quatre méthodes HTTP d’écriture sont refusées.

Le test de création concurrente bloque les deux insertions après leur vérification d’existence. PostgreSQL arbitre ensuite leur UUID commun. Le test de remplacement charge la version dans la transaction B, valide l’écriture A et fait échouer le flush B. Une relecture confirme les données et la version de A.

## Validations exécutées

| Commande | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation sous Java 21 réussie |
| `.\mvnw.cmd -B -ntp test` | 103 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 103 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 disponible |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Profil dev sur 127.0.0.1:8084, avec une base PostgreSQL dédiée et une clé JWT de session |
| `curl.exe` et `Invoke-WebRequest` | Actuator UP, liste et détail 200, tombstone et mauvaise collection 404, lecture anonyme 401, écriture 403. Swagger et OpenAPI 200 avec data en objet générique |
| `psql -c EXPLAIN` | La liste filtrée utilise idx_documents_collection, filtre deleted puis trie et limite les lignes |

Hibernate applique les filtres de projet, de collection et d’état, puis la pagination en base. Les parcours observés n’ont chargé ni opérations ni journal. Le plan sur les fixtures ne suffit pas à justifier un index partiel ou GIN en production.

Le premier démarrage local a chevauché le nettoyage de target par le build Maven. Le serveur a été relancé après compilation des classes sur un port dédié avec une base de vérification. Les ports 8080 à 8083 étaient occupés. La première compilation a relevé que isNaN est un membre de NumericNode. Le contrôle utilise désormais le type approprié. Swagger a initialement décrit data comme une chaîne. Le schéma indique explicitement un objet à propriétés libres.

## Suite

Le futur pipeline Push devra appliquer des limites au corps HTTP avant désérialisation et réunir mutation, résultat d’opération et publication du journal dans une transaction. Voir les [mutations internes](../architecture/document-mutations.md) et le [contrat des lectures](../api/documents-api.md).
