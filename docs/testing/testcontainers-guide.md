# Exécuter les tests PostgreSQL

Démarrer Docker et sélectionner un JDK 21. Depuis `datasync-server`, exécuter sous PowerShell :

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd test
.\mvnw.cmd clean verify
```

Sous Bash, utiliser `./mvnw`. Pour cibler le scénario concurrent, exécuter `.\mvnw.cmd "-Dtest=DocumentOptimisticLockingTest" test`. Maven Surefire découvre les classes suffixées Test ou Tests, y compris les tests PostgreSQL. Les rapports par classe sont disponibles dans target/surefire-reports.

Spring crée un bean PostgreSQLContainer avec l’image postgres:17. @ServiceConnection fournit les paramètres du conteneur au datasource et à Flyway. Le port est dynamique. Chaque contexte Spring possède son conteneur et les tests JPA partagent le contexte mis en cache. Le test de démarrage HTTP utilise un contexte complet distinct. Spring ferme les ressources à la fin du contexte. Testcontainers utilise aussi Ryuk pour le nettoyage.

Docker doit pouvoir télécharger les images au premier lancement. Le fichier .env, la base de développement et docker compose ne sont pas requis pour la suite Maven. Le schéma est installé par Flyway, puis validé par Hibernate à partir d’application.yml. Les erreurs de disponibilité Docker font échouer les tests.
