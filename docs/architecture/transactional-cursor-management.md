# Attribution du curseur

Le trigger de création de projet initialise le compteur à zéro dans la transaction de création. Le service incrémente la ligne par `UPDATE ... RETURNING` à l'intérieur de la transaction Push, après le flush du document et avant l'écriture du journal et du résultat. PostgreSQL conserve le verrou de ligne jusqu'à la fin de la transaction.

```mermaid
sequenceDiagram
    Client->>Push: CREATE
    Push->>DB: Réserver UUID puis insérer et flusher le document
    Push->>DB: Incrémenter le compteur du projet
    Push->>DB: Écrire le snapshot complet et le résultat
    Push->>DB: COMMIT
    Push-->>Client: APPLIED
```

```mermaid
sequenceDiagram
    Client->>Push: Même UUID et même contenu
    Push->>DB: Vérifier les accès et lire le résultat
    Push-->>Client: Résultat d'origine, replayed true
```

```mermaid
sequenceDiagram
    Push->>DB: Réserver, flusher le document et allouer le curseur
    Push->>DB: Écrire le journal et l'audit
    DB--xPush: Échec technique
    Push->>DB: ROLLBACK de toutes les écritures
    Push-->>Client: FAILED, réessayable
```
