# Moteur de résolution

Une mutation ordinaire utilise le verrou optimiste existant. Lorsque le contrôle de version, la suppression ou une collision CREATE la refuse, la transaction est annulée. Le moteur réserve à nouveau l'UUID dans une transaction indépendante, contrôle le périmètre et verrouille le document avant de lire sa version. Une collision hors collection conserve le code générique sans snapshot. Une version de base en avance donne INVALID_BASE_VERSION.

```mermaid
sequenceDiagram
    Client->>Push: Envoyer UPDATE avec une base ancienne
    Push->>PostgreSQL: Annuler la tentative normale
    Push->>PostgreSQL: Réserver puis verrouiller le document autorisé
    Push->>Strategy: Décider sur les snapshots
    Strategy-->>Push: REQUIRE_MANUAL
    Push->>PostgreSQL: Valider le conflit et le résultat
    Push-->>Client: CONFLICT et conflictId
```

UPDATE_UPDATE indique un remplacement sur une base ancienne. UPDATE_DELETE vise un tombstone. DELETE_UPDATE vise une version active plus récente. CREATE_CREATE est une collision d'identité. BASE_SNAPSHOT_UNAVAILABLE indique que la version exacte manque ou que plusieurs entrées ne décrivent pas le même état.
