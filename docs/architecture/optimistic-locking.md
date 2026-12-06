# Versionnement optimiste

Hibernate initialise la version à 0. Le service vérifie que baseVersion est un entier non négatif et correspond à la version chargée. La mise à jour SQL compare aussi la version, ce qui protège contre un autre commit intervenu depuis la lecture. Le flush renvoie la version calculée par Hibernate pour chaque modification effective.

```mermaid
sequenceDiagram
    A->>PostgreSQL: Lire version 0
    B->>PostgreSQL: Lire version 0
    A->>PostgreSQL: UPDATE avec condition version 0
    A->>PostgreSQL: COMMIT version 1
    B->>PostgreSQL: UPDATE avec condition version 0
    PostgreSQL-->>B: Aucune ligne modifiée
    B->>B: Conflit et rollback
```

Un remplacement équivalent conserve la version et la date. L’ordre des propriétés d’objet est sans effet. L’ordre des tableaux compte. Les nombres sont comparés par valeur. Un verrou optimiste valide la version observée au commit de la transaction englobante, y compris en l’absence d’UPDATE. Traiter un conflit en dehors de la transaction échouée.
