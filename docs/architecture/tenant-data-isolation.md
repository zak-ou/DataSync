# Isolation des données tenant

Le chemin d’autorisation part du projet demandé. Le service vérifie l’appartenance à son organisation et la permission précise. Un membre dépourvu de permission reçoit 403. Une ressource hors du périmètre fait l’objet d’un 404.

Les repositories des appareils et collections limitent les résultats au projet. Les lectures documentaires restent bornées à la collection autorisée. L’idempotence utilise l’identifiant d’opération, le projet et l’appareil. Les conflits et le ChangeLog filtrent par projet. L’audit filtre toujours par organisation. V11 garantit l’association appareil-projet des credentials par clé étrangère composite.

```mermaid
erDiagram
    USER ||--o{ ORGANIZATION_MEMBER : belongs
    ORGANIZATION ||--o{ ORGANIZATION_MEMBER : contains
    ORGANIZATION ||--o{ ORGANIZATION_INVITATION : issues
    ORGANIZATION ||--o{ PROJECT : owns
    ORGANIZATION ||--o{ SECURITY_AUDIT_EVENT : records
    PROJECT ||--o{ API_KEY : scopes
    PROJECT ||--o{ DEVICE : contains
    DEVICE ||--o{ DEVICE_CREDENTIAL : authenticates
    PROJECT ||--o{ COLLECTION : contains
    COLLECTION ||--o{ DOCUMENT : contains
```
