# Accès aux données

Chaque interface du package `com.datasync.<feature>.repository` étend JpaRepository avec une clé UUID. Les listes ordinaires utilisent Page et Pageable. Utiliser un tri explicite et stable, par exemple nom puis UUID. Les méthodes héritées comme findById accèdent globalement aux données. Les services devront vérifier l’autorisation et choisir la recherche limitée au propriétaire, au projet et, pour un document, à la collection.

| Repository | Recherches déclarées |
|---|---|
| UserRepository | `findByEmail`, `existsByEmail` |
| ProjectRepository | `findAllByOwnerId`, `findByIdAndOwnerId`, `existsByIdAndOwnerId` |
| DeviceRepository | `findAllByProjectId`, `findByIdAndProjectId`, `existsByIdAndProjectId`, `countByProjectId` |
| SyncCollectionRepository | `findAllByProjectId`, `findByIdAndProjectId`, `findByProjectIdAndName`, `existsByProjectIdAndName` |
| DocumentRepository | `findByIdAndCollection_IdAndCollection_Project_Id`, `findAllByCollection_IdAndCollection_Project_IdAndDeletedFalse`, `findAllByCollection_IdAndCollection_Project_Id` |
| SyncOperationRepository | `findByIdAndProjectId`, `findByIdAndProjectIdAndDeviceId`, `findAllByProjectIdAndStatus`, `findAllByDeviceIdAndProjectId`, `countByProjectIdAndStatus` |
| ChangeLogRepository | `findByProjectIdAndCursorGreaterThanOrderByCursorAsc`, `findFirstByProjectIdOrderByCursorDesc` |

La recherche d’email applique trim et lower au paramètre JPQL, en accord avec la valeur canonique imposée par V1. La colonne reste utilisable par l’index unique. Les autres requêtes sont dérivées des chemins JPA.

Un document avec version Java nulle est nouveau, même avec son UUID client. Hibernate attribue la version initiale lors de l’insertion et compare la version lors des modifications de data et deleted. Les listes actives filtrent deleted=false. La liste complète et la recherche individuelle conservent les tombstones.

SyncOperation possède un UUID client et aucun champ @Version. Pour distinguer une nouvelle demande et une entité relue, Persistable.isNew utilise la date de création renseignée par le callback serveur. save sur une nouvelle instance demande une insertion. Un UUID déjà enregistré provoque ainsi une violation de clé primaire au flush. La reprise atomique d’une requête répétée relève de la future couche de synchronisation.

Le journal renvoie un Slice trié sur le curseur unique du projet. Demander PageRequest.of(0, taille) avec le dernier curseur reçu pour chaque lot. Le filtre est strictement supérieur. La lecture du dernier événement sert à consulter l’état du journal. L’allocation transactionnelle de curseurs relève d’une phase ultérieure.

## Requêtes observées pendant les tests

Hibernate émet pour le journal une requête filtrée par projet et par `cursor > ?`, ordonnée par curseur avec `fetch first ? rows only`. La lecture des lots testés s’effectue sans COUNT. La liste paginée des documents joint collections et projects, filtre les deux identifiants et applique la limite en SQL. Le filtre sur deleted apparaît uniquement pour la liste active. Une Page peut déclencher un COUNT pour son total.

Les associations restent LAZY. Parcourir ensuite les propriétaires ou les collections de chaque résultat pourrait produire des lectures N+1. Les parcours testés ne justifient pas d’ajouter un chargement global ni un index. La volumétrie et les plans de production restent à mesurer avec les futures requêtes métier.
