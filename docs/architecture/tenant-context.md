# Contexte tenant

TenantContext est une valeur immuable comportant tenant, projet, appareil éventuel, identité et permissions. Le projet donne l’organisation de référence. Le contexte de la personne est construit depuis sa membership actuelle. Celui d’une identité applicative provient de la vérification du secret puis reste limité au SecurityContext de la requête Spring Security.

```mermaid
flowchart TD
    A[Projet demandé] --> B[Organisation du projet]
    B --> C[Identité authentifiée]
    C --> D{Type}
    D -->|Plateforme| E[Membership active et rôle]
    D -->|Applicative| F[Comparer projet et organisation du credential]
    E --> G[Vérifier la permission]
    F --> G
    G --> H[Contexte immuable]
```
