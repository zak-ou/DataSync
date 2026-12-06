# Suppression logique

Une suppression autorisée passe deleted à true, fait évoluer la version via Hibernate et conserve l’UUID, la collection et data. Les lectures publiques excluent cette ligne et son décompte. Les recherches internes restent explicitement capables de retrouver les tombstones.

```mermaid
sequenceDiagram
    Caller->>MutationService: softDelete avec baseVersion
    MutationService->>PostgreSQL: Charger le document dans sa collection
    MutationService->>MutationService: Contrôler version et état
    MutationService->>PostgreSQL: UPDATE deleted et version
    MutationService-->>Caller: Document supprimé et version
```

Les mutations suivantes refusent le tombstone et sa clé primaire bloque une nouvelle création. Comme data reste stocké, les informations confidentielles restent soumises aux règles de rétention et d’accès. Les tombstones occupent de l’espace en base. La purge, la restauration et la durée de conservation nécessitent une politique propre.
