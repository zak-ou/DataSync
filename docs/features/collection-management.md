# Gestion des collections

Une collection regroupe les documents d’une application au sein d’un projet. Son nom technique reste stable et son UUID est généré par le serveur. Des projets distincts peuvent utiliser le même nom. Dans un projet donné, PostgreSQL impose l’unicité.

```mermaid
classDiagram
    Project "1" <-- "*" SyncCollection : project
    SyncCollection "1" <-- "*" Document : collection
    class SyncCollection {
        UUID id
        String name
        Instant createdAt
        Instant updatedAt
    }
```

```mermaid
sequenceDiagram
    Client->>API: POST avec JWT et nom technique
    API->>ProjectAccessService: Vérifier le propriétaire
    API->>PostgreSQL: Chercher le nom dans ce projet
    alt Nom disponible
        API->>PostgreSQL: Insérer dans collections
        PostgreSQL-->>API: UUID et dates
        API-->>Client: 201 et Location
    else Nom déjà utilisé
        API-->>Client: 409
    end
```

```mermaid
sequenceDiagram
    Client->>API: GET projet et collection
    API->>CollectionAccessService: Résoudre les deux UUID
    CollectionAccessService->>ProjectAccessService: Vérifier le propriétaire
    CollectionAccessService->>PostgreSQL: Filtrer par UUID et projet
    API-->>Client: 200 ou 404
```

```mermaid
sequenceDiagram
    participant A as Transaction A
    participant B as Transaction B
    participant DB as PostgreSQL
    A->>DB: Nom disponible
    B->>DB: Nom disponible
    A->>DB: Insérer et valider
    B->>DB: Insérer le même couple
    DB-->>B: Violation uk_collection_project_name
    B->>B: Annuler et rendre HTTP 409
```

Le nom sert d’identifiant logique aux futures applications clientes. Sa stabilité évite de casser leurs références. Le [contrat HTTP](../api/collections-api.md) décrit les noms admis et la pagination.
