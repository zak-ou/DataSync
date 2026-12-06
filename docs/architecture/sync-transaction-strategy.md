# Transactions Push

Chaque opération validée utilise une transaction indépendante qui réserve la clé d’opération, appelle la mutation et finalise le résultat. Le processeur obtient APPLIED après le commit. Les opérations du lot exécutent leurs transactions successivement.

```mermaid
sequenceDiagram
    Processor->>Database: BEGIN et réservation PENDING
    Processor->>Database: Mutation puis mise à jour du résultat
    alt Toutes les écritures passent
        Processor->>Database: COMMIT
        Database-->>Processor: APPLIED
    else Écriture échouée
        Processor->>Database: ROLLBACK
        Processor->>Processor: Classifier après rollback
        opt Conflit ou rejet représentable
            Processor->>Database: Nouvelle transaction avec résultat final
        end
    end
```

```mermaid
sequenceDiagram
    A->>DB: Lire version 0
    B->>DB: Lire version 0
    A->>DB: UPDATE version 0 puis COMMIT
    B->>DB: UPDATE version 0
    DB-->>B: Aucune ligne modifiée
    B->>DB: ROLLBACK puis relire et tracer le conflit
```

La clé primaire de SyncOperation garantit la réservation même après un contrôle d’existence concurrent. Un doublon a une réponse générique et laisse intact le résultat initial. Les versions de conflit sont lues après rollback, avec un nouveau contrôle de périmètre.

L’audit couvre les opérations validées dont les références autorisées et les champs peuvent être stockés fidèlement. Les entrées invalides avant réservation, les collections inaccessibles et les échecs techniques n’ont pas d’audit définitif. Un échec de la tentative d’audit locale produit FAILED.

La phase 11 traitera la comparaison des rejouements et la restitution des accusés. La phase 12 réunira document, résultat et ChangeLog dans la même transaction. Avant Pull, prévoir une initialisation du journal qui couvre les documents déjà présents ou repartir d’une base de démonstration isolée.
