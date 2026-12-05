# Scénarios de persistance

| Classe | Ce que le test vérifie dans PostgreSQL |
|---|---|
| UserRepositoryTest | Email canonique, recherche absente, unicité, UUID et audit |
| ProjectRepositoryTest | Propriétaire persisté, projet étranger exclu, pages ordonnées par nom et UUID |
| DeviceRepositoryTest | Rattachement, compteurs par projet et rejet d’un projet inexistant |
| SyncCollectionRepositoryTest | Recherche scopée, pagination et unicité du nom à l’intérieur d’un projet |
| DocumentRepositoryTest | Deux objets JSON de formes différentes sauvegardés puis relus après flush et clear, rejet d’un scalaire, isolation et visibilité du tombstone |
| SyncOperationRepositoryTest | CREATE, UPDATE, DELETE, version de base, payload JSON, recherche par appareil, projet et statut, rejet du doublon et d’un lien inter-projets |
| ChangeLogRepositoryTest | Curseur exclusif, ordre, taille du lot, hasNext, dernier curseur, collisions et collection étrangère |
| DocumentOptimisticLockingTest | Deux connexions transactionnelles lisent la version 0. A valide son écriture. B reçoit OptimisticLockException au flush. Une troisième transaction relit la valeur de A en version 1 |
| DocumentOptimisticLockingTest (rollback) | Deux écritures sont envoyées à PostgreSQL avant une exception volontaire. Une transaction ultérieure vérifie l’absence des deux lignes |
| DataSyncApplicationTests | Chargement du contexte complet, connexion, état Flyway et santé HTTP |

Les tests de contraintes déclenchent le flush et vérifient le nom de la contrainte. Chaque scénario en échec SQL se termine dans sa propre transaction de test. Les transactions qui doivent observer des commits s’exécutent hors de la transaction automatique du test. Leurs données fictives disparaissent avec le conteneur.

Les lectures bornées et les contraintes valident le comportement de la persistance. L’autorisation HTTP, la publication concurrente des curseurs et le traitement des répétitions seront testés avec les fonctionnalités correspondantes.
