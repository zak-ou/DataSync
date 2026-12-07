# Journal des mutations

Chaque CREATE, UPDATE effectif ou DELETE du Push valide le document, son résultat idempotent et une entrée du journal en une transaction. Le curseur positionne l'entrée dans le projet. La version identifie la révision du document. L'UUID de demande identifie l'opération cliente, et l'UUID du journal identifie sa ligne.

Un UPDATE de contenu identique conserve sa version et retourne APPLIED. Un rejeu restitue le résultat initial. Aucun de ces chemins n'affecte le journal. Un conflit, un rejet ou une erreur annulée ne publie rien.

```mermaid
flowchart LR
    Push[SyncOperationProcessor] --> Mutation[DocumentMutationService]
    Push --> Journal[ChangeLogService]
    Journal --> Cursor[CursorAllocationService]
    Mutation --> Doc[(documents)]
    Cursor --> State[(project_sync_state)]
    Journal --> Log[(change_log)]
    Push --> Audit[(sync_operations)]
```

Le journal est interne au backend. [Contrat Push](../api/push-sync-api.md).
