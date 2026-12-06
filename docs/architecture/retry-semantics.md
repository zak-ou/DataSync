# Politique de nouvelle tentative

Un retry renvoie l'opération avec le même UUID et les mêmes champs. Si un résultat définitif a été enregistré, la réponse est un replay. En l'absence de commit, la tentative peut réserver l'UUID et faire la mutation.

| Situation | Action du client |
|---|---|
| Réponse perdue, HTTP 503 ou `FAILED` avec `retryable: true` | Renvoyer les opérations concernées à l'identique, avec temporisation |
| `APPLIED` | Acquitter l'opération et conserver `resultVersion` selon les besoins du client |
| `CONFLICT` | Réconcilier la version, puis attribuer un nouvel UUID à toute nouvelle intention |
| `REJECTED` | Traiter le code. Toute opération corrigée reçoit un nouvel UUID |
| `LEGACY_OPERATION_RESULT_UNAVAILABLE` | Réconcilier par une lecture autorisée. L'UUID historique reste réservé |
| `OPERATION_IN_PROGRESS` persistant | Temporiser. Une ligne PENDING historique demande un diagnostic côté serveur |

Les rejets et conflits métier représentables sont enregistrés après annulation de la tentative de mutation. Une erreur technique annule la réservation et la mutation. Les résultats définitifs d'un lot partiellement traité sont rejoués, tandis que les opérations restées sans résultat durable peuvent être traitées lors de la nouvelle tentative.

Pour une réservation PENDING durable, vérifier l'historique de déploiement et les traces du traitement à partir de l'UUID. Conserver la réservation si le résultat reste indéterminé. La version actuelle du document ne suffit pas pour établir le résultat historique.

```mermaid
sequenceDiagram
    Client->>Push: Envoyer U
    Push->>DB: Réserver U et tenter la mutation
    DB--xPush: Échec technique
    Push->>DB: ROLLBACK réservation et document
    Push-->>Client: FAILED, retryable true
    Client->>Push: Renvoyer U à l'identique
    Push->>DB: Réserver, muter, finaliser et COMMIT
    Push-->>Client: APPLIED, replayed false
```
