# Contexte de DataSync

DataSync s’adresse aux développeurs d’applications mobiles et web utilisées dans des mines, des entrepôts, sur des chantiers ou en zone rurale. Une coupure réseau doit permettre aux utilisateurs de poursuivre la consultation et la saisie.

## Fonctionnement visé

L’application cliente lit et écrit localement via le SDK Flutter. SQLite conserve les documents et une outbox enregistre les opérations en attente. Au retour du réseau, le SDK envoie les opérations au serveur par REST (push), puis récupère les changements des autres appareils (pull). Les reprises doivent préserver les données, éviter les doublons et traiter les modifications concurrentes.

Le serveur central Spring Boot persistera les documents et leurs versions dans PostgreSQL. Un dashboard React permettra de gérer les projets et d'examiner les erreurs de synchronisation et les conflits. Le modèle reste indépendant du métier des applications clientes.

## Fondations actuelles

La phase 1 prépare le serveur Java 21 avec Maven, Spring Boot 3.5, JPA, Flyway et PostgreSQL 17 sous Docker Compose. Les mécanismes de synchronisation suivront la [roadmap](roadmap.md).
