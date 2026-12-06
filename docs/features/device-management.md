# Gestion des appareils

Un appareil représente une installation cliente inscrite dans un projet par son propriétaire. Plusieurs appareils peuvent partager un nom. L’UUID est généré par le serveur et reste stable. Un nouveau POST crée un nouvel enregistrement.

```mermaid
classDiagram
    Project "1" <-- "*" Device : project
    User "1" <-- "*" Device : registeredBy
    class Device {
        UUID id
        String name
        DevicePlatform platform
        Instant lastSyncAt
    }
```

```mermaid
sequenceDiagram
    Client->>DeviceService: POST avec JWT, nom et plateforme
    DeviceService->>ProjectAccessService: Vérifier le propriétaire du projet
    DeviceService->>PostgreSQL: Insérer avec UUID, project_id et registered_by_id
    PostgreSQL-->>DeviceService: Appareil et dates persistées
    DeviceService-->>Client: 201 avec Location et DeviceResponse
```

```mermaid
sequenceDiagram
    Client->>DeviceService: GET projet et appareil
    DeviceService->>ProjectAccessService: Vérifier le propriétaire du projet
    DeviceService->>PostgreSQL: Rechercher par les deux UUID
    DeviceService-->>Client: 200 ou 404
```

Le PATCH nettoie et modifie uniquement le nom. La dernière écriture appliquée l’emporte si deux demandes renomment le même appareil. Le SQL de renommage isole les colonnes name et updated_at. Un suivi de synchronisation mis à jour séparément peut ainsi conserver sa valeur.

Voir le [contrat HTTP](../api/devices-api.md) et la [stratégie d’identité](../architecture/device-identity.md).
