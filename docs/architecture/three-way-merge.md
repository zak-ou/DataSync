# Fusion à trois versions

Le moteur cherche dans le ChangeLog la version de base exacte pour le projet, la collection et le document. À version égale, l'entrée de curseur le plus élevé est retenue si les états concordent. Les snapshots de bootstrap sont admissibles à leur version réelle. Une base manquante ou incohérente demande une revue.

```mermaid
flowchart TD
    A[Comparer base, serveur et client] --> B{Une seule valeur a changé ou égalité}
    B -->|Oui| C[Retenir la modification]
    B -->|Non| D{Objets compatibles}
    D -->|Oui| E[Fusion récursive par clé]
    D -->|Non| F[Enregistrer le JSON Pointer]
    F --> G[Revue manuelle]
```

Une clé absente diffère de null. Les tableaux sont atomiques. Les nombres sont comparés sans perte de précision. Les chemins conflictuels utilisent JSON Pointer. Un seul champ incompatible empêche l'application de toute la fusion. Un document fusionné qui dépasse les limites est soumis à revue.
