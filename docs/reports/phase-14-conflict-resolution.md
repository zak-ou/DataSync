# Phase 14 · Résolution des conflits

La collection porte une stratégie configurée par son propriétaire. MANUAL est la valeur initiale. Le moteur détecte les versions obsolètes et les collisions de documents, puis décide sur l'état verrouillé. Les décisions automatiques sont prises par cinq stratégies pures. Une fusion à trois versions conserve les modifications compatibles et produit des chemins JSON Pointer pour les incompatibilités.

## Architecture et migration

- V10 ajoute la configuration des collections, les métadonnées immuables du résultat Push et la table des conflits. Les colonnes JSONB conservent les snapshots historiques. Une clé étrangère composite lie le conflit à son opération et son périmètre. L'index par projet et date sert la liste générale. Les index par statut, collection et document servent les filtres de projet.
- `ConflictDetectionService`, `ConflictStrategyResolver`, les cinq stratégies, `ThreeWayMergeService` et `ConflictResolutionService` séparent détection, décision et mutation. Le moteur récupère la version de base dans ChangeLog, bootstrap compris. [Moteur](../architecture/conflict-resolution-engine.md).
- `ConflictManagementService` et `ConflictController` exposent la configuration et la consultation, ainsi que la résolution versionnée et l'abandon. Les détails exigent l'autorisation du projet et sont non stockables en cache. Les résolutions manuelles exigent leur propre UUID et empreinte. [API](../api/conflicts-api.md).
- Une mutation effective valide document, curseur, journal et audit dans une même transaction. Les décisions qui conservent le serveur et les replays gardent le curseur. L'état historique de Push subsiste après la résolution manuelle. [Transactions](../architecture/conflict-transaction-management.md).

## Vérifications

`mvnw.cmd -B -ntp clean compile` a réussi avec le JDK installé 22 et une cible Java 21. Le premier passage `mvnw.cmd -B -ntp test` a exécuté 147 tests, avec 146 réussites, un échec et aucun test ignoré. Le test en échec comparait deux réponses de résolution dont les horodatages différaient dans leurs fractions de seconde. Le moteur aligne désormais ses horodatages sur la précision PostgreSQL à l'écriture.

`mvnw.cmd -B -ntp clean verify` a réussi avec 151 tests exécutés et réussis, 0 échec, 0 erreur et 0 ignoré. Le JAR Spring Boot a été produit.

`docker compose up -d`, `pg_dump` et `pg_restore` ont préparé une copie de la base V9. Le démarrage via `mvnw.cmd spring-boot:run` y a appliqué V10. L'essai final du JAR a vérifié Actuator UP, Swagger, les snapshots du conflit, la résolution manuelle puis son rejeu après redémarrage avec le même horodatage. Le rejeu du Push original a conservé PENDING. Une fusion a ensuite produit un snapshot visible par Pull avec celui de la résolution manuelle. `psql` a confirmé V10 dans l'historique Flyway.

La suite PostgreSQL couvre la fusion, les conflits en attente, l'idempotence des deux API, la version attendue, les tombstones, le rollback et la concurrence des résolutions. [Scénarios](../testing/conflict-test-scenarios.md).

## Décisions et limites

LAST_WRITE_WINS reflète l'ordre d'acceptation côté serveur. La fusion traite les tableaux comme des valeurs indivisibles et conserve une revue manuelle si la base est indisponible. Une collision CREATE ne déclenche pas de remplacement automatique. Une résolution manuelle contre un tombstone peut conserver l'état serveur. Les snapshots stockés augmentent le volume historique et restent soumis aux autorisations du projet.
