# Scénarios de validation multi-tenant

- TenantMigrationTest part d’une base PostgreSQL à V10, crée deux projets historiques et un jeu d’opérations, conflit, document et curseur. Elle compare les lignes avant et après V11.
- TenantSecurityIntegrationTest vérifie les rôles par organisation, les refus hors périmètre, la révocation de membership, le transfert concurrent, les invitations bloquées, les scopes et révocations des credentials, ainsi que les événements d’audit.
- RolePermissionMappingTest vérifie les permissions explicites et l’immutabilité.
- PushIntegrationTest vérifie les régressions de synchronisation, de concurrence, de replay et de résolution des conflits.
- DataSyncApplicationTests vérifie le démarrage PostgreSQL, l’historique Flyway et Actuator UP par HTTP.

Les tests de membership insèrent les appartenances de leurs fixtures dans PostgreSQL. L’endpoint d’acceptation reste bloqué en attente de la vérification d’adresse.
