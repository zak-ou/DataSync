# Contrôle d’accès par rôle

RolePermissionMapping déclare les ensembles immuables. AuthorizationService résout les permissions. ProjectAccessService et les services de ressources choisissent la permission selon l’action. Les règles de gestion d’un rôle complètent cette décision.

```mermaid
flowchart TD
    A[Identité utilisateur] --> B[Membership de l’organisation de la ressource]
    B --> C{Organisation active}
    C -->|Oui| D[Rôle organisation]
    D --> E{Permission demandée}
    C -->|Non| F[Refuser]
    E -->|Accordée| G[Contraintes métier]
    E -->|Absente| F
```

[Matrice des permissions](../security/permission-matrix.md).
