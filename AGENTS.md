# Travailler sur DataSync

Lire le [contexte produit](docs/project-context.md) et la [roadmap](docs/roadmap.md). DataSync prépare une plateforme de synchronisation pour applications à connexion intermittente. Respecter le périmètre de la phase autorisée. En phase 1, limiter les changements au socle backend.

Écrire le code Java en anglais sous com.datasync, avec des noms explicites. Garder les configurations communes dans application.yml et les réglages locaux dans application-dev.yml. Fournir les secrets par environnement. Confier les évolutions du schéma à Flyway et conserver Hibernate en mode validate.

Depuis datasync-server, utiliser `./mvnw clean compile`, `./mvnw test` et `./mvnw clean package` (Windows : `.\mvnw.cmd`). Les tests démarrent le contexte avec PostgreSQL. Suivre le [README](README.md) pour préparer les variables et la base. Vérifier les tests et le healthcheck avant de clôturer une phase.
