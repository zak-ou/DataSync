# Autorisation par projet et appareil

Chaque route exige un JWT valide. ProjectAccessService et CurrentUserService vérifient que le projet appartient au sujet du JWT. Un administrateur suit la même règle. L’inscription associe ce propriétaire comme registeredBy et fixe le projet à partir du chemin.

```mermaid
flowchart TD
    Start[Requête Bearer] --> Identity{Identité de plateforme valide}
    Identity -->|Non| U[401]
    Identity -->|Oui| Owner{Projet du propriétaire}
    Owner -->|Non| P[404 projet]
    Owner -->|Oui| Route{Accès individuel}
    Route -->|Non| OK[Inscrire ou lister dans le projet]
    Route -->|Oui| Match{Appareil trouvé par UUID et projet}
    Match -->|Non| D[404 appareil]
    Match -->|Oui| Access[Consulter ou renommer]
```

Le filtre sur projectId s’applique aux résultats et aux compteurs. Le détail et le PATCH cherchent par deviceId et projectId, y compris si les deux projets appartiennent au même compte. Le DTO d’écriture rejette les tentatives de réaffectation et les propriétés inconnues. L’API ne divulgue pas le projet réel auquel appartient un appareil inaccessible.
