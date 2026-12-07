# Ordre des commits dans un projet

Les mutations de documents distincts peuvent travailler simultanément. Elles se sérialisent à l'attribution du curseur du même projet. Les opérations du lot gardent une transaction par mutation. Deux projets écrivent sur des lignes de compteur distinctes. Les curseurs sont locaux au projet.

```mermaid
sequenceDiagram
    A->>DB: Incrémenter le compteur et obtenir n
    B->>DB: Incrémenter le même compteur
    Note over B,DB: Attend la libération de la ligne
    A->>DB: COMMIT de n
    DB-->>B: Attribue n+1
    B->>DB: COMMIT de n+1
```

```mermaid
flowchart LR
    Flush[Écritures du document] --> Lock[Verrou du compteur]
    Lock --> Publish[Insérer journal et résultat]
    Publish --> Commit[Commit rend n visible et libère la ligne]
    Commit --> Next[Un autre écrivain peut obtenir n+1]
```

Le chemin d'écriture réserve l'UUID, prend les verrous documentaires lors du flush, puis verrouille le compteur. Les dernières opérations sont des écritures de journal et d'audit. En cas de rollback le compteur retrouve sa valeur précédente. Un écrivain en attente peut réutiliser le curseur annulé. La sérialisation peut limiter les écritures d'un projet très sollicité. Les logs distinguent le temps d'allocation et la durée globale de traitement Push.
