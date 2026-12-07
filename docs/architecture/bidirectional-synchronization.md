# Synchronisation entre appareils

Les deux appareils d'un projet partagent le même flux, avec chacun une position locale. Le client maintiendra ses opérations en attente et la progression Pull séparément. `lastSyncAt` conserve sa sémantique Push et le GET ne confirme aucune application locale.

```mermaid
sequenceDiagram
    A->>Push: UPDATE
    Push->>Journal: Valider document et changement n
    B->>Pull: Lire après n-1
    Pull-->>B: UPDATE n
    A->>Pull: Lire après n-1
    Pull-->>A: UPDATE n également
```
