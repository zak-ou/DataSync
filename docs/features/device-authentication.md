# Authentification des appareils

L’appareil est d’abord enregistré via le flux de gestion existant. Un membre doté de DEVICE_PROVISION ou un backend porteur d’une clé avec devices:provision émet ensuite un credential pour l’appareil enregistré. Chaque émission exige la confirmation explicite du partage de tout le flux du projet avec cet appareil.

Le credential donne accès au Push et au Pull pour l’appareil auquel il est lié. La rotation se fait par émission d’un nouveau credential puis révocation de l’ancien. [Contrat HTTP](../api/device-credentials-api.md).

```mermaid
sequenceDiagram
    participant D as Appareil
    participant S as DataSync
    participant J as Journal
    D->>S: Push avec Authorization Device
    S->>S: Vérifier projet et appareil
    S->>J: Appliquer et journaliser ensemble
    D->>S: Pull avec curseur et même identité
    S->>J: Lire une page du projet
    S-->>D: Changements et nextCursor
```
