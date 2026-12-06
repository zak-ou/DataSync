# Stratégie d'idempotence

Le contrôleur conserve le contrat Push avec un résultat par entrée, dans l'ordre. Le service traite le lot séquentiellement. Le processeur calcule l'empreinte d'une entrée valide et utilise une transaction indépendante pour la réservation, la mutation et la finalisation. Le service d'enregistrement vérifie le périmètre puis arbitre la réservation avec la clé primaire. IdempotencyService compare l'empreinte et restitue le résultat durable.

```mermaid
flowchart LR
    Client --> Controller[PushController]
    Controller --> Batch[PushSynchronizationService]
    Batch --> Processor[SyncOperationProcessor]
    Processor --> Fingerprint[OperationFingerprintService]
    Fingerprint --> JSON[CanonicalJsonSerializer]
    Processor --> Recording[SyncOperationRecordingService]
    Recording --> Replay[IdempotencyService]
    Processor --> Mutation[DocumentMutationService]
    Recording --> Operations[(sync_operations)]
    Mutation --> Documents[(documents)]
```

```mermaid
sequenceDiagram
    Client->>Push: Nouvelle opération valide
    Push->>DB: BEGIN, vérifier le périmètre et réserver PENDING
    Push->>DB: Muter le document
    Push->>DB: Finaliser APPLIED avec resultVersion puis COMMIT
    Push-->>Client: APPLIED, replayed false
```

```mermaid
sequenceDiagram
    Client->>Push: Renvoyer le même UUID et contenu
    Push->>DB: Vérifier les accès et lire la réservation
    DB-->>Push: Empreinte et résultat final
    Push-->>Client: Résultat enregistré, replayed true
```

La migration V8 ajoute `request_fingerprint`, `fingerprint_version` et `current_version`. Les autres champs durables suffisent à restituer le résultat. La version d'un conflit est lue lors de son enregistrement et conservée pour les relectures ultérieures. Les anciennes lignes ne contiennent pas le résultat historique complet pour les conflits de version. Elles conservent leur UUID sans backfill. Une ligne PENDING déjà durable reste réservée.

```mermaid
flowchart TD
    Start[Entrée validée] --> Access{Périmètre autorisé}
    Access -->|Non| Denied[Refuser l'accès]
    Access -->|Oui| Match{Ligne dans le périmètre}
    Match -->|Absente| Reserve[Insérer avec contrainte unique]
    Reserve -->|Collision| Read[Rollback puis lecture dans une nouvelle transaction]
    Read -->|Aucune ligne autorisée| Reused[IDEMPOTENCY_KEY_REUSED]
    Read -->|Ligne autorisée| Check{Collection et empreinte compatibles}
    Match -->|Présente| Check
    Check -->|Non| Reused
    Check -->|Oui| Pending{PENDING}
    Pending -->|Oui| Retry[OPERATION_IN_PROGRESS]
    Pending -->|Non| Hash{Empreinte connue}
    Hash -->|Non| Legacy[LEGACY_OPERATION_RESULT_UNAVAILABLE]
    Hash -->|Oui| Replay[Restituer le résultat final]
    Reserve -->|Insertion réussie| Process[Appliquer la règle du lot et traiter]
```

La phase 12 pourra enregistrer le changement et son curseur dans la transaction d'une mutation effective. La branche de rejeu rend le résultat avant l'appel à la mutation.

Les résultats individuels permettent de compter séparément les exécutions, les replays et les réutilisations de clé. Les futurs compteurs `datasync.sync.operations.executed`, `datasync.sync.operations.replayed` et `datasync.sync.operations.key_reused` pourront utiliser les décisions du processeur sans inclure d'UUID dans leurs dimensions.
