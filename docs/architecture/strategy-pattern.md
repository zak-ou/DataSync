# Stratégies par collection

Le registre Spring vérifie l'unicité et la présence des cinq stratégies. Les stratégies lisent un contexte de snapshots et renvoient une décision. Le service de mutation traite l'écriture, l'optimistic locking et la validation JSONB.

```mermaid
classDiagram
    ConflictResolutionStrategy <|.. ServerWinsStrategy
    ConflictResolutionStrategy <|.. ClientWinsStrategy
    ConflictResolutionStrategy <|.. LastWriteWinsStrategy
    ConflictResolutionStrategy <|.. FieldLevelMergeStrategy
    ConflictResolutionStrategy <|.. ManualResolutionStrategy
    ConflictStrategyResolver --> ConflictResolutionStrategy
```

SERVER_WINS garde la version serveur et retourne CONFLICT avec KEEP_SERVER. CLIENT_WINS applique la proposition pour UPDATE_UPDATE et peut écraser une modification serveur. LAST_WRITE_WINS utilise le même choix pour UPDATE_UPDATE, selon l'ordre d'acceptation et de verrouillage du serveur. Les horloges d'appareils ne participent pas à cette décision. FIELD_LEVEL_MERGE combine les modifications compatibles. MANUAL garde le conflit en attente. Le changement de stratégie affecte les prochaines détections.
