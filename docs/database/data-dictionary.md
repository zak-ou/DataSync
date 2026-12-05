# Dictionnaire des données

Types PostgreSQL prévus pour la phase 3. Les initialisations décrivent le comportement Java visé. Les dates d’audit reflètent l’horloge du serveur. Chaque clé primaire implique un index unique.

## User · `users`

Utilisateur propriétaire de projets.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID serveur | PK | 550e8400-e29b-41d4-a716-446655440000 |
| name | name | String | varchar(100) | non | À fournir | — | Inventaire |
| email | email | String | varchar(254) | non | À fournir | unique | dev@example.org |
| passwordHash | password_hash | String | varchar(255) | non | À fournir | — | empreinte encodée |
| role | role | UserRole | varchar(16) | non | USER | — | USER |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| updatedAt | updated_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Unicité sur (email). Index de la clé primaire et de l’email unique. Normalisation de l’email dans le futur service.

## Project · `projects`

Application cliente et frontière d’isolation.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID serveur | PK | 550e8400-e29b-41d4-a716-446655440000 |
| name | name | String | varchar(100) | non | À fournir | — | Inventaire |
| description | description | String | varchar(500) | oui | null | — | Stocks de terrain |
| owner | owner_id | User | uuid | non | À fournir | FK → users.id | 550e8400-e29b-41d4-a716-446655440000 |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| updatedAt | updated_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Index sur owner_id.

## Device · `devices`

Installation enregistrée pour un projet.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID serveur | PK | 550e8400-e29b-41d4-a716-446655440000 |
| name | name | String | varchar(100) | non | À fournir | — | Inventaire |
| platform | platform | DevicePlatform | varchar(16) | non | À fournir | — | ANDROID |
| project | project_id | Project | uuid | non | À fournir | FK → projects.id | 550e8400-e29b-41d4-a716-446655440000 |
| registeredBy | registered_by_id | User | uuid | non | À fournir | FK → users.id | 550e8400-e29b-41d4-a716-446655440000 |
| lastSyncAt | last_sync_at | Instant | timestamptz | oui | null | — | 2026-12-05T10:00:00Z |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| updatedAt | updated_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Index sur project_id et registered_by_id. last_sync_at sert au monitoring. L’identifiant ne suffit pas pour authentifier l’appareil.

## SyncCollection · `collections`

Groupe de documents d’un projet.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID serveur | PK | 550e8400-e29b-41d4-a716-446655440000 |
| name | name | String | varchar(100) | non | À fournir | — | Inventaire |
| project | project_id | Project | uuid | non | À fournir | FK → projects.id | 550e8400-e29b-41d4-a716-446655440000 |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| updatedAt | updated_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Unicité sur (project_id, name). L’index unique couvre les recherches par projet.

## Document · `documents`

Document générique créé hors ligne.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID client | PK | 550e8400-e29b-41d4-a716-446655440000 |
| collection | collection_id | SyncCollection | uuid | non | À fournir | FK → collections.id | 550e8400-e29b-41d4-a716-446655440000 |
| data | data | JsonNode | jsonb | non | À fournir | — | {"stock":7} |
| version | version | Long | bigint | non | Hibernate (0 attendu) | — | 1 |
| deleted | deleted | boolean | boolean | non | false | — | false |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| updatedAt | updated_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Index sur collection_id. UUID global partagé par tous les projets. Les tombstones restent consultables.

## SyncOperation · `sync_operations`

Demande envoyée par un appareil.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID client | PK | 550e8400-e29b-41d4-a716-446655440000 |
| device | device_id | Device | uuid | non | À fournir | FK → devices.id | 550e8400-e29b-41d4-a716-446655440000 |
| collection | collection_id | SyncCollection | uuid | non | À fournir | FK → collections.id | 550e8400-e29b-41d4-a716-446655440000 |
| documentId | document_id | UUID | uuid | non | À fournir | — | 550e8400-e29b-41d4-a716-446655440000 |
| type | type | OperationType | varchar(16) | non | À fournir | — | UPDATE |
| payload | payload | JsonNode | jsonb | oui | null | — | {"stock":7} |
| baseVersion | base_version | Long | bigint | oui | null | — | 0 |
| resultVersion | result_version | Long | bigint | oui | null | — | 1 |
| status | status | OperationStatus | varchar(16) | non | PENDING | — | PENDING |
| errorCode | error_code | String | varchar(64) | oui | null | — | VERSION_CONFLICT |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |
| processedAt | processed_at | Instant | timestamptz | oui | null | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Index sur (device_id, status) et collection_id. Vérifier la concordance des projets et les règles conditionnelles des champs décrites ci-dessous.

## ChangeLog · `change_log`

Publication immuable d’un changement validé.

| Attribut | Colonne | Java | PostgreSQL | NULL | Initialisation | Clé | Exemple |
|---|---|---|---|---|---|---|---|
| id | id | UUID | uuid | non | UUID serveur | PK | 550e8400-e29b-41d4-a716-446655440000 |
| cursor | cursor | Long | bigint | non | À fournir | — | 42 |
| project | project_id | Project | uuid | non | À fournir | FK → projects.id | 550e8400-e29b-41d4-a716-446655440000 |
| collection | collection_id | SyncCollection | uuid | non | À fournir | FK → collections.id | 550e8400-e29b-41d4-a716-446655440000 |
| documentId | document_id | UUID | uuid | non | À fournir | — | 550e8400-e29b-41d4-a716-446655440000 |
| operationType | operation_type | OperationType | varchar(16) | non | À fournir | — | UPDATE |
| snapshot | snapshot | JsonNode | jsonb | oui | null | — | {"stock":7} |
| version | version | Long | bigint | non | À fournir | — | 1 |
| createdAt | created_at | Instant | timestamptz | non | Horloge serveur | — | 2026-12-05T10:00:00Z |

Contraintes et index envisagés. Unicité sur (project_id, cursor). L’index unique permet la lecture ordonnée par projet. Prévoir un index sur collection_id et vérifier son appartenance au projet.

Pour CREATE, baseVersion est facultative. UPDATE et DELETE exigent une version de référence. CREATE et UPDATE portent des données, DELETE peut omettre le payload. resultVersion suit une application réussie et processedAt un traitement définitif. Un changement publié conserve la version résultante du document et son snapshot ou les informations nécessaires à la propagation d’une suppression.
