# Gestion des documents

Un document stocke un objet JSON et appartient à une collection. Le client fournit un UUID global. Le serveur conserve l’identifiant, tient l’audit et gère la version. Les lectures publiques s’adressent aux propriétaires des projets. Les mutations sont des primitives internes.

```mermaid
classDiagram
    Project "1" <-- "*" SyncCollection : project
    SyncCollection "1" <-- "*" Document : collection
    class Document {
        UUID id
        JsonNode data
        Long version
        boolean deleted
    }
```

Le [contrat HTTP](../api/documents-api.md) décrit les deux lectures. Le [stockage JSONB](../architecture/jsonb-storage.md) précise les limites de validation, et les [mutations internes](../architecture/document-mutations.md) décrivent la transaction et les étapes futures.
