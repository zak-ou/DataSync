# Snapshots JSONB

CREATE et UPDATE produisent une copie complète du contenu résultant après flush, avec la version Hibernate effective. DELETE conserve le document logique et inscrit un tombstone de snapshot SQL NULL. Le type et la version suffisent au futur lecteur. Les identifiants restent dans leurs colonnes. La copie défensive à l'écriture et à la lecture sépare l'état historique du document courant.

```mermaid
sequenceDiagram
    Client->>Push: UPDATE avec version de base
    Push->>DB: Contrôler la version et flusher les données effectives
    opt La version a avancé
        Push->>DB: Allouer le curseur et copier le contenu résultant
    end
    Push->>DB: Écrire le résultat et valider
```

```mermaid
sequenceDiagram
    Client->>Push: DELETE avec version de base
    Push->>DB: Flusher deleted=true et lire la version
    Push->>DB: Allouer le curseur et insérer DELETE avec snapshot NULL
    Push->>DB: Écrire le résultat et valider
```

Les snapshots complets simplifient l'application future d'un changement côté client et augmentent le volume de stockage.
