# Schéma relationnel PostgreSQL

Les migrations V1 à V11 créent ce schéma. Les UUID document_id des opérations et du journal sont des références logiques.

```mermaid
erDiagram
    users {
        uuid id PK
        varchar(100) name
        varchar(254) email UK
        varchar(255) password_hash
        varchar(16) role
        timestamptz created_at
        timestamptz updated_at
    }
    organizations {
        uuid id PK
        varchar(100) name
        varchar(100) slug UK
        varchar(500) description
        varchar(16) status
        uuid created_by FK
        uuid personal_user_id UK
        timestamptz created_at
        timestamptz updated_at
    }
    organization_members {
        uuid id PK
        uuid organization_id FK
        uuid user_id FK
        varchar(16) role
        timestamptz created_at
        timestamptz updated_at
    }
    organization_invitations {
        uuid id PK
        uuid organization_id FK
        varchar(254) email
        varchar(16) role
        bytea token_hash UK
        varchar(16) status
        uuid invited_by FK
        timestamptz created_at
        timestamptz expires_at
        timestamptz accepted_at
        uuid accepted_by FK
    }
    api_keys {
        uuid id PK
        uuid project_id FK
        varchar(100) name
        bytea key_hash
        varchar(80) scopes
        uuid created_by FK
        timestamptz created_at
        timestamptz expires_at
        timestamptz last_used_at
        timestamptz revoked_at
    }
    device_credentials {
        uuid id PK
        uuid device_id FK
        uuid project_id FK
        bytea credential_hash
        timestamptz created_at
        timestamptz expires_at
        timestamptz revoked_at
    }
    security_audit_events {
        uuid id PK
        uuid organization_id FK
        uuid project_id FK
        varchar(24) actor_type
        uuid actor_id
        varchar(64) action
        varchar(32) resource_type
        uuid resource_id
        varchar(16) outcome
        uuid request_id
        timestamptz created_at
    }
    projects {
        uuid id PK
        varchar(100) name
        varchar(500) description
        uuid owner_id FK
        uuid organization_id FK
        timestamptz created_at
        timestamptz updated_at
    }
    devices {
        uuid id PK
        varchar(100) name
        varchar(16) platform
        uuid project_id FK
        uuid registered_by_id FK
        timestamptz last_sync_at
        timestamptz created_at
        timestamptz updated_at
    }
    collections {
        uuid id PK
        varchar(100) name
        uuid project_id FK
        timestamptz created_at
        timestamptz updated_at
    }
    documents {
        uuid id PK
        uuid collection_id FK
        jsonb data
        bigint version
        boolean deleted
        timestamptz created_at
        timestamptz updated_at
    }
    sync_operations {
        uuid id PK
        uuid project_id FK
        uuid device_id FK
        uuid collection_id FK
        uuid document_id
        varchar(16) type
        jsonb payload
        bigint base_version
        bigint result_version
        varchar(16) status
        varchar(64) error_code
        timestamptz created_at
        timestamptz processed_at
    }
    change_log {
        uuid id PK
        bigint cursor
        uuid project_id FK
        uuid collection_id FK
        uuid document_id
        varchar(16) operation_type
        jsonb snapshot
        bigint version
        timestamptz created_at
    }
    users ||--o{ organizations : createdBy
    users ||--o{ organization_members : member
    organizations ||--o{ organization_members : contains
    organizations ||--o{ organization_invitations : invites
    users ||--o{ organization_invitations : invitedBy
    organizations ||--o{ projects : owns
    users ||--o{ projects : historicalOwner
    projects ||--o{ api_keys : authenticates
    projects ||--o{ device_credentials : scopes
    devices ||--o{ device_credentials : credential
    organizations ||--o{ security_audit_events : audits
    projects ||--o{ security_audit_events : projectEvents
    projects ||--o{ devices : project
    users ||--o{ devices : registeredBy
    projects ||--o{ collections : project
    collections ||--o{ documents : collection
    projects ||--o{ sync_operations : project
    devices ||--o{ sync_operations : device
    collections ||--o{ sync_operations : collection
    projects ||--o{ change_log : project
    collections ||--o{ change_log : collection
```

Les clés étrangères composites de sync_operations associent device_id et collection_id au même project_id. Celle de change_log associe collection_id à project_id. La contrainte de device_credentials associe device_id et project_id à la ligne devices correspondante. Les cibles devices et collections possèdent une clé unique (id, project_id). Les autres contraintes uniques composites portent sur `collections(project_id, name)` et `change_log(project_id, cursor)`. Le dictionnaire précise la nullabilité, les index et les contraintes inter-projets.
