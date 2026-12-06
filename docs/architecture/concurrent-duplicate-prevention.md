# Réservations concurrentes

La clé primaire globale de `sync_operations` arbitre les insertions. Une lecture préalable permet le rejeu sans écriture. Si deux transactions voient l'UUID absent, l'insertion JPA force la vérification de la clé avec `saveAndFlush`. Le perdant d'une collision sur cette contrainte quitte sa transaction avant de relire la réservation sous contrôle d'accès. Lorsque le gagnant annule sa transaction, PostgreSQL peut laisser l'autre insertion aboutir.

Le délai de verrou PostgreSQL s'applique à la tentative de réservation. Il vaut 5000 ms par défaut et se règle via `datasync.sync.idempotency.lock-timeout-ms`. À expiration, le serveur répond `FAILED` avec `OPERATION_IN_PROGRESS` et `retryable: true`. Le réglage initial de la transaction est rétabli après une réservation réussie.

```mermaid
sequenceDiagram
    A->>DB: INSERT UUID U
    B->>DB: INSERT UUID U
    Note over B,DB: Attend la résolution de A
    A->>DB: Mutation puis COMMIT du résultat
    DB-->>B: Collision de clé primaire
    B->>DB: ROLLBACK puis lecture autorisée de U
    DB-->>B: Empreinte et résultat durables
```
