# Validation de l'idempotence

| Couverture | Vérification |
|---|---|
| Canonicalisation et empreinte | Clés imbriquées réordonnées, tableaux, valeurs nulles, chaînes Unicode, décimaux exacts et variation de chaque champ du périmètre |
| Rejeu d'un résultat | CREATE, UPDATE, DELETE, conflit et rejet après évolution du document, compteurs et versions historiques |
| Lot | Deux entrées identiques, rejeu avant la règle du document, lot indépendant rejoué et lot mêlant réussite, conflit et échec technique |
| Concurrence PostgreSQL | Deux transactions attendent sur PostgreSQL. Vérifier une mutation pour deux empreintes identiques, puis un rejet pour l'empreinte concurrente différente |
| Rollback et retry | Forcer l'échec de la finalisation après la mutation. Vérifier l'absence d'audit et de document, retirer l'obstacle et renvoyer le lot |
| Délai de verrou | Retenir le verrou de réservation, attendre le résultat réessayable, libérer le verrou et réessayer |
| Périmètres | Projet ou appareil différent, autre collection et propriétaire remplacé |
| Compatibilité | Ligne sans empreinte, ligne PENDING historique, migration et rejeu après redémarrage du serveur |

Les tests d'intégration utilisent MockMvc, Flyway et PostgreSQL 17 sous Testcontainers. Pour le scénario réseau, envoyer une opération sans exploiter la première réponse puis renvoyer le même corps. Le [fichier HTTP](../api/requests/idempotency.http) reprend les cas de rejeu et d'isolation.
