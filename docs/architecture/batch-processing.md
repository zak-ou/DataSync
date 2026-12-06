# Traitement des lots

Le lecteur borne la lecture à la limite du corps plus un octet avant de désérialiser. Il applique cette règle aussi lorsque Content-Length est absent. Le parseur limite les nombres à 1000 caractères, la profondeur à 160 et les chaînes au plafond du corps. Le document applique ensuite ses propres limites, racine comprise.

| Propriété | Défaut |
|---|---|
| datasync.sync.max-batch-size | 50 |
| datasync.sync.max-request-bytes | 2097152 |
| datasync.documents.max-bytes | 262144 |
| datasync.documents.max-depth | 32 |

Le plafond d’octets s’applique au lot entier, indépendamment du nombre d’opérations. Configurer les propriétés dans application.yml ou passer `--datasync.sync.max-batch-size` et `--datasync.sync.max-request-bytes` au lancement.

La première nouvelle opération réservée dans le lot pour un document occupe sa place, même si sa mutation échoue. Un rejeu est évalué avant cette règle et ne consomme aucune place. Une nouvelle opération visant un document déjà occupé reçoit REPEATED_DOCUMENT, sous réserve de ses contrôles d’accès et de réservation. Le client regroupera ses modifications compatibles ou attendra une version confirmée.

```mermaid
flowchart LR
    Op1[1. CREATE] --> Ok1[APPLIED]
    Ok1 --> Op2[2. UPDATE obsolète]
    Op2 --> Conflict[CONFLICT]
    Conflict --> Op3[3. DELETE]
    Op3 --> Ok3[APPLIED]
    Ok3 --> Response[Résultats 1, 2 et 3]
```
