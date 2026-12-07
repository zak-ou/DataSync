# Phase 13 · Pull et synchronisation incrémentale

Le GET Pull lit les changements validés d'un projet, par curseur et dans l'ordre. Il renvoie les snapshots du journal, y compris les tombstones et les entrées issues du bootstrap. Un JWT valide, un projet détenu par son titulaire et un appareil rattaché à ce projet sont requis.

## Architecture et décisions

- `PullController` valide les paramètres, renvoie `Cache-Control: no-store` et expose le contrat Swagger. `PullRequest`, `PullResponse` et `ChangeResponse` évitent d'exposer les entités. `ChangeResponseMapper` lit le snapshot historique.
- `PullSynchronizationService` lit le compteur et les Slice du journal depuis une vue PostgreSQL REPEATABLE READ en lecture seule. La route ne modifie ni les données ni `lastSyncAt`. [Transaction de lecture](../architecture/incremental-synchronization.md).
- Les pages sont limitées à 500 événements et à environ 4 Mio de JSON d'événements. Un premier événement dépassant le budget peut être retourné seul. Le curseur suivant correspond au dernier événement renvoyé. Un curseur en avance répond 400. [API](../api/pull-api.md).
- Le stockage et l'index V9 sont réutilisés. Java et SQL gardent des entiers 64 bits. Les clients Web doivent préserver la précision des entiers lors de la lecture. [Pagination](../architecture/cursor-based-pagination.md).

## Vérifications

Les tests couvrent les snapshots et tombstones, les différents appareils, l'isolation, les curseurs invalides, la pagination en nombre et en octets, ainsi que la lecture pendant des Push en attente sur un curseur. [Scénarios](../testing/pull-test-scenarios.md).

Le JDK temporaire utilisé précédemment ne fournissait plus la configuration de la JVM. La validation de cette phase utilise le JDK 22 installé avec une cible de compilation Java 21.

`mvnw.cmd -B -ntp clean compile` et `mvnw.cmd -B -ntp test` ont réussi. Ce passage de `test` a exécuté 141 tests, tous réussis, avec 0 échec, 0 erreur et 0 ignoré.

`mvnw.cmd -B -ntp clean verify` a exécuté les 144 tests de l'état final, dont les trois derniers cas unitaires, avec 144 réussites, 0 échec, 0 erreur et 0 ignoré. Le JAR Spring Boot a été produit.

`docker compose up -d` a confirmé PostgreSQL 17 disponible. Le démarrage par `mvnw.cmd spring-boot:run` en profil dev sur une copie de la base V9 a confirmé Actuator `UP` et Swagger accessible. Les appels HTTP ont récupéré les trois entrées de bootstrap de deux projets, dont deux tombstones, puis ont vérifié la page vide et l'erreur `CURSOR_AHEAD_OF_SERVER`.

### Mesures locales

Sur une copie PostgreSQL 17 sous Docker Desktop, un projet contenait 10 000 événements de test avec des descriptions allant jusqu'à 512 caractères. Les requêtes HTTP locales repartent du curseur 5 000 et incluent l'authentification. Les comptes SQL proviennent des statistiques de session Hibernate.

| Limite | Taille du corps | Durée HTTP | Requêtes JDBC |
|---|---:|---:|---:|
| 1 | 759 octets | 72 ms | 5 |
| 100 | 68 873 octets | 355 ms | 11 |
| 500 | 248 801 octets | 777 ms | 36 |

`EXPLAIN (ANALYZE, BUFFERS)` a utilisé `uk_change_log_project_cursor` pour 17 événements, avec 8 blocs déjà en mémoire et 0,273 ms côté serveur. Les tests concurrents vérifient que le Pull lit une page vide pendant les écritures non validées et retrouve les événements après leur commit. Les mesures HTTP restent des observations ponctuelles de cet environnement local.

## Limites

Le client reste responsable de l'application ordonnée et de la sauvegarde atomique de sa position. Le serveur continuera de proposer une page si le client répète son curseur. La résolution des conflits locaux et le protocole de rétention restent des évolutions distinctes. [Contrat client](../architecture/client-cursor-management.md).
