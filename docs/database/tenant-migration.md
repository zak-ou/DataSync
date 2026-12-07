# Migration V11 vers les organisations

V11 crée les organisations et memberships, ajoute une colonne de projet nullable, crée un espace personnel par propriétaire historique et associe ses projets. Elle impose ensuite la clé étrangère et la présence de organization_id. Les identifiants sont conservés. Les appareils, collections, documents, opérations, conflits, journaux et compteurs de curseur restent intacts. Arrêter les instances V10 avant la migration et redémarrer uniquement avec le modèle d’autorisation V11. Les versions précédentes autorisent encore par propriétaire historique.

Le déclencheur de compatibilité initialise l’espace personnel lorsqu’un ancien chemin écrit un projet sans organisation. Les nouvelles API écrivent l’organisation explicitement. owner_id reste l’auteur historique du projet. Le rôle courant est déterminé par la membership.

```mermaid
flowchart LR
    A[Projets historiques et owner_id] --> B[Organisation personnelle par propriétaire]
    B --> C[Membership OWNER]
    C --> D[Backfill organization_id]
    D --> E[Clé étrangère et NOT NULL]
```
