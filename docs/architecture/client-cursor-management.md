# Curseur local du SDK

Le SDK conservera une position par projet et installation. Il appliquera les versions et tombstones dans l'ordre, dans la même transaction SQLite que l'enregistrement de nextCursor. Il conservera l'ancienne position après un rollback. Si une mutation locale attend, il devra conserver les données nécessaires à la résolution ou suspendre l'application de la page.

```mermaid
sequenceDiagram
    SDK->>SQLite: BEGIN
    SDK->>SQLite: Appliquer les changements par curseur
    SDK->>SQLite: Enregistrer nextCursor
    alt Tout est appliqué
        SDK->>SQLite: COMMIT
    else Écriture locale en échec
        SDK->>SQLite: ROLLBACK
    end
```

```mermaid
sequenceDiagram
    SDK->>Pull: Lire après n
    Pull-->>SDK: Page
    Note over SDK: Échec avant commit local
    SDK->>Pull: Redemander après n
    Pull-->>SDK: Événements historiques et éventuels nouveaux événements
```
