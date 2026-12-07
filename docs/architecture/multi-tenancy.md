# Architecture multi-tenant

DataSync utilise une base PostgreSQL et un schéma partagés. Une organisation possède les projets. Les tables métier conservent leurs relations de projet existantes. Les contrôles d’accès précèdent la lecture ou l’écriture de ressources métiers.

```mermaid
flowchart LR
    Client --> SpringSecurity
    SpringSecurity --> AuthorizationService
    AuthorizationService --> Services
    Services --> PostgreSQL
    PostgreSQL --> Organizations
    PostgreSQL --> Projects
    PostgreSQL --> Journal
```

```mermaid
classDiagram
    class TenantContext
    class AuthorizationService
    class ProjectAccessService
    class CredentialAuthenticationProvider
    ProjectAccessService --> AuthorizationService
    AuthorizationService --> TenantContext
    CredentialAuthenticationProvider --> TenantContext
```

[Isolation des données](tenant-data-isolation.md) · [Contexte](tenant-context.md) · [Identités](identity-model.md).
