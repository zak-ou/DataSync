# Roadmap du backend

Les phases 1 à 16 sont validées dans leur périmètre. La prochaine phase prévue concerne les tests avancés et la documentation.

1. Initialisation du projet — validée avec PostgreSQL et Actuator.
2. Modélisation des données et entités JPA — compilation et tests unitaires validés. Voir le [rapport](reports/phase-02-data-modeling.md).
3. Migrations Flyway — schéma physique, contraintes SQL et démarrage validés. Voir le [rapport](reports/phase-03-database-migrations.md).
4. Repositories et tests de persistance — validés sur PostgreSQL avec Testcontainers. Voir le [rapport](reports/phase-04-persistence-layer.md).
5. Authentification et sécurité — validées sur PostgreSQL avec 38 tests et vérification HTTP. Voir le [rapport](reports/phase-05-authentication-security.md).
6. Gestion des projets — validée avec 53 tests et des vérifications HTTP. Voir le [rapport](reports/phase-06-project-management.md).
7. Gestion des appareils — validée avec 65 tests et des vérifications HTTP. Voir le [rapport](reports/phase-07-device-management.md).
8. Gestion des collections — validée avec 80 tests et des vérifications HTTP. Voir le [rapport](reports/phase-08-collection-management.md).
9. Gestion des documents JSONB — validée avec 103 tests et des vérifications HTTP. Voir le [rapport](reports/phase-09-document-management.md).
10. Push Synchronization — validée avec 123 tests et des vérifications HTTP. Voir le [rapport](reports/phase-10-push-synchronization.md).
11. Idempotency — validée avec 133 tests et un rejeu HTTP après redémarrage. Voir le [rapport](reports/phase-11-idempotency.md).
12. ChangeLog — validée avec 138 tests, migration de données et vérification après redémarrage. Voir le [rapport](reports/phase-12-changelog.md).
13. Pull Synchronization — validée avec 144 tests et des vérifications HTTP, dont une lecture du bootstrap et un essai sur 10 000 événements. Voir le [rapport](reports/phase-13-pull-synchronization.md).
14. Conflict Resolution — validée avec 151 tests, dont la concurrence des résolutions et le rollback du journal. Voir le [rapport](reports/phase-14-conflict-resolution.md).
15. Multi-tenancy, RBAC et sécurité avancée — validée avec 159 tests, la migration V10 → V11 et des vérifications HTTP. Voir le [rapport](reports/phase-15-multi-tenancy.md).
16. Monitoring et observabilité — validée avec 185 tests, une pile Prometheus/Grafana/Jaeger et neuf alertes. Voir le [rapport](reports/phase-16-observability.md).
17. Tests avancés et documentation
18. CI/CD et déploiement
