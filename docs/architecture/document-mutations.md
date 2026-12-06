# Mutations de documents

Le service interne reçoit des UUID de projet, collection et document. Il résout le périmètre avec le contrôle de propriété actuel. La future authentification des clients de synchronisation devra vérifier ce périmètre avec sa propre politique. La création utilise le chemin INSERT de Spring Data JPA, déclenché par une version Long nulle. Un conflit de clé primaire est retourné avec un message uniforme, y compris si l’UUID appartient à un autre projet.

```mermaid
sequenceDiagram
    Caller->>MutationService: create avec UUID et données
    MutationService->>Access: Vérifier projet et collection
    MutationService->>MutationService: Valider et copier data
    MutationService->>PostgreSQL: INSERT et flush
    PostgreSQL-->>Caller: Version 0 ou collision UUID
```

```mermaid
sequenceDiagram
    Caller->>MutationService: replace avec baseVersion et data
    MutationService->>Access: Charger le document dans son périmètre
    MutationService->>MutationService: Valider version, état et JSON
    MutationService->>PostgreSQL: Remplacer data et contrôler la version
    MutationService-->>Caller: Version résultante ou conflit
```

Le remplacement porte sur l’objet entier. Un champ omis disparaît. Les données entrantes et les réponses sont copiées pour isoler les valeurs mutables. Les mutations participent à la transaction de l’appelant et les erreurs annulent son travail.

```mermaid
flowchart TD
    Controller[Futur PushController] --> Push[Futur service Push]
    Push --> Auth[Autorisation et idempotence]
    Push --> Mutation[DocumentMutationService]
    Push --> Op[SyncOperation et ChangeLog]
    Mutation --> DB[(PostgreSQL)]
    Op --> DB
```

Le futur pipeline englobera la mutation, le résultat de l’opération et la publication du journal dans une transaction atomique. Un conflit implique de sortir de la transaction avant de produire le résultat métier. Les primitives actuelles constituent la fondation de stockage.
