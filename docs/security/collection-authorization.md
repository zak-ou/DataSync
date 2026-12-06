# Autorisation par projet et collection

ProjectAccessService vérifie la propriété du projet à partir du sujet JWT. Le rôle ADMIN suit la même règle. CollectionAccessService effectue ensuite une recherche par projet et UUID pour le détail, dans la transaction appelante.

```mermaid
flowchart TD
    Start[Requête Bearer] --> Identity{Identité valide}
    Identity -->|Non| U[401]
    Identity -->|Oui| Owner{Projet du propriétaire}
    Owner -->|Non| P[404 projet]
    Owner -->|Oui| Route{Détail}
    Route -->|Non| OK[Créer ou lister dans le projet]
    Route -->|Oui| Match{Collection trouvée dans le projet}
    Match -->|Non| C[404 collection]
    Match -->|Oui| Read[Retourner la collection]
```

Les recherches et compteurs utilisent le projet du chemin. Deux projets d’un même compte restent isolés. Le DTO d’écriture rejette les identifiants, dates et propriétés supplémentaires. Les routes de documents, de renommage et de suppression restent soumises au refus par défaut.
