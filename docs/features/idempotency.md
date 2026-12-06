# Idempotence du Push

Le client génère un UUID par intention de mutation et conserve l'opération complète jusqu'à réception d'un résultat définitif. Si la connexion se coupe après le commit, il peut renvoyer la même opération dans un autre lot. PostgreSQL conserve le résultat initial, y compris les versions, tant que la ligne existe.

Le serveur renvoie le statut métier d'origine avec `replayed: true`. `replayedOperations` compte ces résultats parmi les statuts habituels du lot. Modifier une opération exige un nouvel UUID, notamment après résolution d'un conflit. Deux opérations aux UUID différents suivent les règles ordinaires de mutation.

```mermaid
sequenceDiagram
    Client->>Push: UPDATE, UUID U, baseVersion 0
    Push->>PostgreSQL: Commit document v1 et résultat U
    Push--xClient: Réponse perdue
    Client->>Push: Même opération U
    Push->>PostgreSQL: Lire le résultat U autorisé
    Push-->>Client: APPLIED v1, replayed true
```

La garantie porte sur les effets d'une opération enregistrée et sur son résultat durable. Les messages réseau peuvent être retransmis ou perdus.

Le futur SDK enregistrera l'UUID et le contenu de l'opération dans l'outbox SQLite avant son premier envoi. Il conservera l'entrée à l'identique pendant les tentatives et l'enlèvera après avoir enregistré localement le résultat définitif.

Les lignes restent conservées sans expiration automatique. Le volume de `sync_operations` croît avec les opérations, et l'audit conserve les payloads JSONB, qui peuvent contenir des données métier sensibles. La politique de rétention devra couvrir ces payloads et les sauvegardes. Une future purge devra tenir compte de la durée maximale hors ligne et conserver suffisamment d'information sur les UUID pour empêcher une nouvelle exécution.

Voir le [contrat HTTP](../api/push-sync-api.md) et les [règles de nouvelle tentative](../architecture/retry-semantics.md).
