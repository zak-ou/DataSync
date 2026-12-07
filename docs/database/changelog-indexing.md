# Index de lecture du ChangeLog

La contrainte unique V7 sur `(project_id, cursor)` fournit l'index B-tree utilisé par une lecture `WHERE project_id = ? AND cursor > ? ORDER BY cursor LIMIT ?`. La pagination par curseur évite un OFFSET croissant. Le repository conserve un Slice borné. L'index de collection existant reste disponible. V9 n'ajoute aucun index redondant.

Sur une copie PostgreSQL 17 avec 30 000 entrées de test réparties sur trois projets, `EXPLAIN (ANALYZE, BUFFERS)` a utilisé `uk_change_log_project_cursor` avec les deux conditions d'index. Le plan a lu 50 lignes et 9 blocs déjà présents en mémoire. Le temps observé était de 0,083 ms pour cet échantillon local. La transaction de test a été annulée.

```mermaid
erDiagram
    PROJECTS ||--|| PROJECT_SYNC_STATE : possede
    PROJECTS ||--o{ CHANGE_LOG : publie
    COLLECTIONS ||--o{ CHANGE_LOG : regroupe
    PROJECT_SYNC_STATE {
        uuid project_id PK
        bigint last_cursor
    }
    CHANGE_LOG {
        uuid id PK
        uuid project_id FK
        uuid collection_id FK
        uuid document_id
        bigint cursor
        bigint version
        jsonb snapshot
        boolean bootstrap
    }
```
