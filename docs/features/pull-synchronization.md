# Synchronisation descendante

Pull renvoie les changements validés d'un projet depuis le dernier curseur appliqué par l'appareil. La lecture inclut les écritures du même appareil et les tombstones. Le serveur lit les snapshots du journal. Un client peut répéter une page après une interruption.

```mermaid
flowchart LR
    Client --> Controller[PullController]
    Controller --> Service[PullSynchronizationService]
    Service --> Access[Projet et appareil]
    Service --> State[(project_sync_state)]
    Service --> Journal[(change_log)]
```

[Contrat HTTP](../api/pull-api.md).
