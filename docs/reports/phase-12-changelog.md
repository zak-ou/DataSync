# Phase 12 · ChangeLog et curseurs transactionnels

Les mutations effectives du Push inscrivent leur état résultant dans le journal PostgreSQL. Un compteur par projet garantit que les lecteurs voient les curseurs dans l'ordre des commits. Un rollback annule ensemble la mutation, le compteur, le journal et l'audit d'opération.

## Implémentation

- V9 ajoute `project_sync_state`, un trigger d'initialisation des nouveaux projets et le marqueur `bootstrap`. Les documents historiques sont inscrits dans un ordre déterministe après le plus grand curseur existant. Les versions, les documents et les résultats idempotents historiques sont conservés. [Bootstrap](../database/changelog-bootstrap.md).
- `ProjectSyncState` représente le compteur. Son repository expose la lecture par projet. `CursorAllocationService` l'incrémente par `UPDATE ... RETURNING` dans la transaction appelante. [Allocation](../architecture/transactional-cursor-management.md).
- `SyncOperationProcessor` appelle `ChangeLogService` après le flush du document et avant la finalisation de l'audit. `ChangeLog` porte une copie du snapshot pour CREATE et UPDATE et un snapshot absent pour DELETE. Un UPDATE sans changement conserve sa version. Un replay, un conflit, un rejet ou un UPDATE sans changement ne crée aucune entrée. [Snapshots](../architecture/changelog-snapshot-strategy.md).
- Les écritures prennent le verrou du compteur après le flush du document et le libèrent au commit ou au rollback. Le scope du journal et du lecteur est le projet. L'index unique existant sert la lecture par curseur. [Ordre des commits](../architecture/sync-commit-ordering.md) et [index](../database/changelog-indexing.md).

## Vérifications

Docker Compose et PostgreSQL 17 ont servi une copie de la base de démonstration V8. V9 a créé trois entrées de bootstrap dont deux tombstones. La comparaison des snapshots, versions et types avec les documents d'origine n'a trouvé aucun écart. Le démarrage et le redémarrage avec `mvnw.cmd spring-boot:run` ont confirmé Actuator `UP` et Swagger accessible. Les appels HTTP CREATE, UPDATE et DELETE ont produit exactement les curseurs 1, 2 et 3, avec les versions 0, 1 et 2. Un lot rejoué après redémarrage, comprenant aussi un conflit, a conservé le curseur à 3.

`EXPLAIN (ANALYZE, BUFFERS)` sur 30 000 entrées réparties dans trois projets a sélectionné l'index `uk_change_log_project_cursor` pour une page de 50 lignes. La transaction qui a généré ce jeu d'essai a été annulée.

Sur PostgreSQL 17 sous Docker Desktop local, un `UPDATE ... RETURNING` isolé a pris 1,223 ms côté psql et l'insertion d'un journal a pris 1,428 ms côté serveur, contraintes comprises. Le snapshot ASCII de 1 055 octets occupait 1 072 octets en JSONB selon `pg_column_size`, hors index et métadonnées de ligne. Pour le lot HTTP rejoué après redémarrage, la somme des durées applicatives individuelles était de 125 ms pour quatre entrées. Cette somme exclut l'enveloppe HTTP. Le test concurrent a observé deux écrivains en attente dans un projet et une écriture réussie dans un autre avant la libération du verrou. Ces mesures locales ponctuelles ne fixent aucun seuil de débit.

Dans une deuxième copie V8, `psql -1 -v ON_ERROR_STOP=1` a exécuté le SQL de V9 sur un projet avec une entrée préexistante au curseur 17. L'entrée a été préservée et le bootstrap du projet a commencé au curseur 18. Le compteur de chaque projet a été vérifié contre le dernier curseur du journal.

Le premier lancement Maven a partagé le répertoire `target` avec le démarrage de l'application et a échoué avec des classes manquantes. La validation a ensuite été relancée après la fin des deux processus, avec les commandes Maven en séquence.

| Commande | Résultat |
|---|---|
| `mvnw.cmd -B -ntp clean compile` | Compilation réussie sous Java 21 |
| `mvnw.cmd -B -ntp test` | 138 exécutés, 138 réussis, 0 échec, 0 erreur, 0 ignoré |
| `mvnw.cmd -B -ntp clean verify` | 138 exécutés, 138 réussis, 0 échec, 0 erreur, 0 ignoré. JAR Spring Boot produit |

## Limites et préparation du Pull

La ligne du compteur sérialise la fin des transactions d'un même projet. Les snapshots complets augmentent le volume du journal. V9 demande une fenêtre sans écrivain de l'ancienne version durant le bootstrap. La base conserve les entrées sans politique d'expiration. La prochaine phase pourra s'appuyer sur le Slice borné par projet et par curseur, et devra définir comment appliquer le bootstrap puis reprendre après expiration d'un curseur. [Rétention](../architecture/changelog-retention.md).
