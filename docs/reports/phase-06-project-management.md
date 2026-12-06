# Phase 6 · Gestion des projets

L’API expose la création, la liste paginée, le détail et la modification des projets sous /api/v1/projects. Le DTO ProjectResponse contient les métadonnées et l’UUID du propriétaire. La création retourne l’URI relative de la ressource dans Location.

## Fichiers et règles

| Emplacement | Changements |
|---|---|
| project.controller | ProjectController et contrat OpenAPI |
| project.dto | CreateProjectRequest, UpdateProjectRequest et ProjectResponse |
| project.mapper | ProjectMapper |
| project.service | ProjectService et ProjectAccessService |
| common.response et security.service | PageResponse et CurrentUserService |
| Fichiers Java modifiés | Project, ProjectRepository, SecurityConfig et ApiErrors |
| Tests JUnit | ProjectIntegrationTest, ProjectServiceTest et ProjectAccessServiceTest |
| Documentation | Guides fonctionnel et d’autorisation, contrat et requêtes HTTP, README et roadmap |

Le propriétaire provient exclusivement du sujet JWT validé. CurrentUserService rejette les comptes absents. ProjectAccessService limite chaque lecture et écriture au propriétaire, y compris pour ADMIN. Les projets absents et étrangers produisent le même détail 404. La liste applique le filtre en base, avec un tri stable par date et UUID et une taille maximale de 100.

La création ignore les propriétés supplémentaires. PATCH accepte uniquement le nom et la description, préserve les champs omis et efface la description si elle vaut null. Une requête vide reçoit 400. La modification verrouille la ligne du propriétaire au sein de sa transaction. Deux modifications de champs distincts sont préservées. Pour le même champ, la dernière transaction appliquée l’emporte. Les migrations précédentes suffisent.

## Scénarios

Les huit tests unitaires couvrent la création normalisée, le propriétaire issu du contexte, le compte absent, le mapping d’une page et du détail, les champs omis, la suppression de la description et les recherches de propriété. Les sept tests HTTP sur PostgreSQL couvrent aussi les totaux cloisonnés, le tri en cas d’égalité des dates, les JWT absents ou invalides, les champs non modifiables, ADMIN, les entrées invalides et deux PATCH parallèles.

## Vérifications locales

| Commandes exécutées | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation réussie sous Java 21 |
| `.\mvnw.cmd -B -ntp test` | 53 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 53 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d`, `docker compose ps` | PostgreSQL 17 sain |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Serveur dev démarré sur 127.0.0.1:8081 avec une base dédiée et une clé JWT de session |
| `Invoke-WebRequest` | Création 201. Liste, détail et PATCH 200. Projet étranger en GET et PATCH 404. Liste anonyme 401 |
| `curl.exe` et `Invoke-WebRequest` | Actuator UP, Swagger et OpenAPI 200. Preflight PATCH autorisé depuis localhost:5173 |
| `psql -c EXPLAIN` | Le plan de la liste filtrée utilise idx_projects_owner puis trie et limite les lignes |

Le port 8080 était occupé par une autre instance de DataSync. La vérification a utilisé un port distinct. Le premier contrôle OpenAPI a révélé que Springdoc décrivait les setters Jackson comme JsonNode. Les annotations des setters exposent désormais deux chaînes, avec null permis pour description. Les quatre opérations déclarent bearerAuth.

Le SQL Hibernate de la liste applique le filtre de propriétaire, le tri et la limite. Le SQL du PATCH vérifie le propriétaire avant le verrou et sa clause UPDATE omet owner_id. Aucune lecture des appareils, collections ou documents n’a été observée sur ces parcours. Le plan évalué sur la base de vérification ne suffit pas à estimer la performance en production.

## Suite

La future gestion des appareils pourra réutiliser ProjectAccessService au sein de sa transaction. Les identités et permissions des clients SDK relèvent des phases prévues. Voir le [contrat des projets](../api/projects-api.md) et le [contrôle d’accès](../security/project-authorization.md).
