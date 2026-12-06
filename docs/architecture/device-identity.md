# Identité d’une installation

L’UUID identifie un enregistrement administratif. Le futur SDK devra conserver l’UUID attribué entre les redémarrages. Deux enregistrements portant le même nom obtiennent des UUID distincts. La plateforme déclarée renseigne le contexte de l’installation.

Le propriétaire du projet inscrit les appareils avec son identité de plateforme. Les applications distribuées utiliseront des mécanismes d’enrôlement et des credentials dédiés. Connaître l’UUID ne confère aucun accès.

```mermaid
flowchart LR
    Owner[Propriétaire avec JWT] --> Admin[API administrative]
    Admin --> Project[Projet DataSync]
    Tablet[Installation tablette avec UUID] -. futur enrôlement .-> Project
    Desktop[Installation desktop avec UUID] -. futur enrôlement .-> Project
    Project -. opérations authentifiées et autorisées .-> Sync[Futur moteur Push et Pull]
```

lastSyncAt représentera la dernière synchronisation réussie. Cette date ne mesure ni la présence en ligne ni la dernière activité observée. Le curseur suivra la position dans le journal. updatedAt représente la modification des métadonnées.

Le futur moteur vérifiera les credentials du client, son droit d’utiliser l’appareil, la concordance projet/appareil/collection, la validité de l’opération, l’idempotence et la version du document.
