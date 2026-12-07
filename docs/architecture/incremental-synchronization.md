# Synchronisation incrémentale

La requête prend une vue PostgreSQL read-only REPEATABLE READ pendant au plus 15 secondes au niveau transaction Spring. Le compteur validé et les pages internes utilisent la même vue. Le verrou d'écriture du compteur ne bloque pas la lecture MVCC. La transaction se termine avant la requête HTTP suivante.

```mermaid
sequenceDiagram
    Client->>Pull: GET avec cursor et limit
    Pull->>DB: Vérifier propriétaire et appareil
    Pull->>DB: Lire le compteur du projet
    Pull->>DB: Lire les événements après le curseur
    Pull-->>Client: Page ordonnée et nextCursor
```

```mermaid
sequenceDiagram
    Reader->>DB: Prendre la vue du journal
    Writer->>DB: Valider le curseur n+1
    DB-->>Reader: Page limitée à la vue initiale
    Reader->>DB: Nouvelle requête après le dernier curseur reçu
    DB-->>Reader: Curseur n+1 disponible
```
