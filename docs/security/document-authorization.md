# Autorisation de lecture des documents

Le sujet du JWT détermine le propriétaire. Le contrôle résout ensuite la collection dans le projet et le document actif dans cette collection. Le rôle ADMIN suit le même contrôle. Les compteurs de la liste utilisent les mêmes filtres et excluent les tombstones.

```mermaid
flowchart TD
    JWT[Bearer valide] --> Owner{Projet du propriétaire}
    Owner -->|Oui| Collection{Collection du projet}
    Collection -->|Oui| Document{Document actif dans la collection}
    Document -->|Oui| Response[200]
    Owner -->|Non| Missing[404]
    Collection -->|Non| Missing
    Document -->|Non| Missing
```

Les chemins d’écriture sont refusés par la politique Spring Security. Un UUID client identifie une ressource. L’autorisation repose sur le JWT et les associations en base. Les erreurs utilisent des messages génériques sans contenu métier.
