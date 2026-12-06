# Moteur Push

```mermaid
flowchart LR
    Client --> Controller[PushController]
    Controller --> Reader[Lecteur JSON borné]
    Reader --> Batch[PushSynchronizationService]
    Batch --> Validator[PushOperationValidator]
    Batch --> Processor[SyncOperationProcessor]
    Processor --> Recorder[SyncOperationRecordingService]
    Processor --> Mutations[DocumentMutationService]
    Recorder --> DB[(PostgreSQL)]
    Mutations --> DB
```

```mermaid
sequenceDiagram
    Client->>Controller: POST avec lot et JWT
    Controller->>Batch: Enveloppe validée
    Batch->>Recorder: Autoriser projet et appareil
    loop Opérations dans l’ordre
        Batch->>Processor: Traiter une opération validée
        Processor-->>Batch: Résultat après transaction
    end
    Batch-->>Client: HTTP 200 et compteurs
```

```mermaid
sequenceDiagram
    Processor->>PostgreSQL: Insérer réservation PENDING
    Processor->>DocumentMutationService: CREATE avec UUID client
    DocumentMutationService->>PostgreSQL: INSERT document et flush
    Processor->>PostgreSQL: APPLIED et version 0
    PostgreSQL-->>Processor: COMMIT
```

```mermaid
sequenceDiagram
    Processor->>PostgreSQL: Réserver UPDATE
    Processor->>DocumentMutationService: Comparer baseVersion et remplacer data
    DocumentMutationService->>PostgreSQL: UPDATE optimiste si changement
    Processor->>PostgreSQL: APPLIED et version confirmée
```

```mermaid
sequenceDiagram
    Processor->>PostgreSQL: Réserver DELETE
    Processor->>DocumentMutationService: Contrôler version et état
    DocumentMutationService->>PostgreSQL: Marquer deleted et conserver data
    Processor->>PostgreSQL: APPLIED et version du tombstone
```

Le champ lastSyncAt représente la date serveur du dernier échange Push traité. Sa mise à jour monotone est tentée après le lot. Un incident sur cette écriture ne modifie pas les résultats déjà validés.
