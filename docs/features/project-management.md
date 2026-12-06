# Gestion des projets

Un projet représente une application cliente DataSync. Son propriétaire est l’utilisateur de la plateforme identifié par le JWT. Le serveur génère son UUID, conserve les dates d’audit et accepte plusieurs projets de même nom.

```mermaid
sequenceDiagram
    Client->>API: POST /api/v1/projects
    API->>CurrentUserService: Charger le compte du sujet JWT
    API->>PostgreSQL: Insérer le projet avec owner_id
    PostgreSQL-->>API: Projet persisté
    API-->>Client: 201 avec Location et ProjectResponse
```

```mermaid
sequenceDiagram
    Client->>API: GET /api/v1/projects/{projectId}
    API->>ProjectAccessService: Rechercher par projet et propriétaire
    ProjectAccessService->>PostgreSQL: SELECT filtré
    PostgreSQL-->>API: Ligne autorisée ou résultat vide
    API-->>Client: 200 ou 404
```

```mermaid
sequenceDiagram
    Client->>API: PATCH /api/v1/projects/{projectId}
    API->>ProjectAccessService: Verrouiller le projet du propriétaire
    ProjectAccessService->>PostgreSQL: SELECT avec verrou d’écriture
    API->>PostgreSQL: Appliquer les champs présents et valider
    API-->>Client: 200 avec les dates relues
```

Les PATCH sont sérialisés par projet. Des modifications de champs distincts sont conservées. Pour le même champ, la dernière transaction appliquée l’emporte. Le client ne fournit pas de version ni de précondition. La création et la modification relisent l’état persisté afin d’exposer la précision des dates PostgreSQL.

Le [contrat HTTP](../api/projects-api.md) décrit les paramètres et les réponses.
