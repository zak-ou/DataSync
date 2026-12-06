# Tests Push

Les tests unitaires couvrent la validation par type, les limites d’enveloppe, l’absence de Content-Length, l’ordre et les compteurs, le refus après une erreur de stockage et la continuité après une défaillance de lastSyncAt.

Les tests d’intégration utilisent PostgresTestConfiguration, Flyway, MockMvc et la chaîne JWT. Ils couvrent CREATE, UPDATE, DELETE, les conflits métier, la conservation des tombstones, les erreurs locales, les doublons, les lectures et écritures transverses refusées, les JWT absents ou invalides et les plafonds de parsing et de document.

Pour les courses, une transaction PostgreSQL de contrôle attend que les deux requêtes soient bloquées au niveau de l’écriture. La libération permet de vérifier un seul gagnant. Le test d’atomicité fait échouer la finalisation SQL d’une opération après sa mutation. Les deux opérations voisines restent validées.

Depuis le module serveur, lancer `./mvnw -Dtest=PushIntegrationTest test` ou l’équivalent `.\mvnw.cmd "-Dtest=PushIntegrationTest" test` sous Windows. Exécuter clean verify pour l’ensemble des phases.
