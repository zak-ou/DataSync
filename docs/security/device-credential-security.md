# Sécurité des credentials appareils

Le format ds_dc_ reprend un identifiant public et un secret indépendant de 256 bits. La clé étrangère composite lie l’appareil au projet. Le credential ne transmet aucune permission administrative. La revendication deviceId de Push ou de Pull doit correspondre exactement à l’appareil authentifié.

```mermaid
flowchart LR
    D[Authorization Device] --> H[Vérifier hash, échéance et révocation]
    H --> T[Projet et appareil issus de PostgreSQL]
    T --> P[Vérifier projet et appareil de la requête]
    P --> S[Autoriser Push ou Pull]
```

Le Pull partage le journal complet du projet. Réserver les credentials aux projets où cette visibilité est légitime.
