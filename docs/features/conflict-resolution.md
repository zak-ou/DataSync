# Résolution des conflits

Une version serveur plus récente déclenche la stratégie configurée sur la collection. Une version cliente supérieure est rejetée. L'UUID d'une demande rejouée conserve sa décision historique. La stratégie initiale est MANUAL. Le propriétaire peut consulter les versions et snapshots, résoudre ou abandonner les demandes en attente.

```mermaid
flowchart LR
    Push --> Reserve[Réservation idempotente]
    Reserve --> Detect[Détecter et verrouiller le document]
    Detect --> Engine[Choisir une stratégie]
    Engine --> Conflict[(sync_conflicts)]
    Engine --> Mutate[Mutation effective]
    Mutate --> Journal[(ChangeLog)]
    Journal --> Pull
```

[Contrat HTTP](../api/conflicts-api.md).
