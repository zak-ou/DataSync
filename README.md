# DataSync

DataSync est une plateforme Offline First destinée aux applications qui doivent rester utilisables pendant les coupures réseau. À terme, le SDK enregistrera localement les opérations et les synchronisera avec le serveur au retour de la connexion.

```text
Application → SDK Flutter → SQLite + Outbox → moteur de synchronisation → API REST → serveur → PostgreSQL
```

Flyway installe le schéma au démarrage et Hibernate valide son mapping. Les [instructions de validation](docs/database/schema-validation.md) couvrent les tests Java et SQL. Voir aussi la [roadmap](docs/roadmap.md) et le [contexte produit](docs/project-context.md).

## Organisation

- `datasync-server/` contient le module Maven, son wrapper, les sources Java et le test de contexte.
- `datasync-server/src/main/resources/` contient les profils Spring et le dossier des migrations Flyway.
- `compose.yaml` définit PostgreSQL 17 et, avec le profil `observability`, Prometheus, Grafana, Alertmanager et Jaeger.
- `.env.example` fournit les valeurs locales à adapter. `AGENTS.md` décrit les conventions du dépôt.

## Démarrage local

Installer un JDK 21, Git et Docker avec Compose. Démarrer le moteur Docker. Le wrapper télécharge Maven au premier lancement. À la racine, copier `.env.example` vers `.env` et remplacer `change_me` par un mot de passe local avant la première initialisation du volume. Conserver des valeurs simples sans espaces ni métacaractères shell pour utiliser les commandes ci-dessous.

```sh
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

Compose lit automatiquement le fichier `.env`. Pour démarrer le serveur de développement, transmettre ces mêmes valeurs au processus. Les tests Maven démarrent leur propre PostgreSQL 17 avec Docker. Voir le [guide Testcontainers](docs/testing/testcontainers-guide.md). Utiliser une base locale dédiée au développement.

**PowerShell**, depuis la racine du dépôt

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^([A-Z_]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
$env:SPRING_PROFILES_ACTIVE = 'dev'
cd datasync-server
.\mvnw.cmd clean compile
.\mvnw.cmd test
.\mvnw.cmd clean package
.\mvnw.cmd spring-boot:run
```

**Bash**, depuis la racine, avec votre fichier local de confiance

```bash
set -a
source .env
set +a
export SPRING_PROFILES_ACTIVE=dev
cd datasync-server
bash mvnw clean compile
bash mvnw test
bash mvnw clean package
bash mvnw spring-boot:run
```

**IntelliJ IDEA** — importer `datasync-server/pom.xml`, sélectionner le JDK 21 puis créer une configuration Application pour `com.datasync.DataSyncApplication`. Dans *Environment variables*, saisir les variables de `.env` et `SPRING_PROFILES_ACTIVE=dev`. Pour les tests lancés depuis l’IDE, sélectionner le JDK 21 et démarrer Docker.

## Authentification locale

Générer une clé avec `openssl rand -base64 32` et définir `JWT_SECRET` dans le fichier local ou dans le processus Spring. Sous PowerShell, générer et injecter une clé dans la session avec `$env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))`. Toujours utiliser une clé aléatoire pour le démarrage. Les tests utilisent une clé de fixture.

Avec le profil dev, l’interface est accessible à `/swagger-ui/index.html`. Le parcours d’inscription, de connexion et de profil est documenté dans l’[API d’authentification](docs/api/authentication-api.md).

Après authentification, créer, lister, consulter et modifier ses projets via `/api/v1/projects`. Le [contrat des projets](docs/api/projects-api.md) décrit la pagination, PATCH et les exemples HTTP.

Les membres disposant des permissions d’appareils peuvent inscrire, lister, consulter et renommer les appareils de leurs projets. Voir le [contrat des appareils](docs/api/devices-api.md).

Les permissions de collection autorisent la création et la consultation des collections du projet. Voir le [contrat des collections](docs/api/collections-api.md).

La permission de lecture de documents donne accès aux documents actifs dans les collections autorisées. Le [contrat des documents](docs/api/documents-api.md) décrit les lectures et la préparation d’un jeu local.

Le moteur Push traite les opérations de documents par lot. Le [contrat Push](docs/api/push-sync-api.md) décrit les limites et la préparation d’un essai local.

## Vérification

Dans un second terminal, exécuter `curl http://localhost:8080/actuator/health` (adapter le port si nécessaire). La réponse attendue est `{"status":"UP"}`. Le test de contexte interroge PostgreSQL via JDBC et vérifie l’absence de migrations Flyway en attente. Flyway peut créer sa table technique d’historique dès le premier démarrage. Hibernate valide le schéma.

Le JAR exécutable est produit dans `datasync-server/target/`. Arrêter le serveur avec Ctrl+C et PostgreSQL avec `docker compose stop` depuis la racine. Le volume conserve les données.

## Organisations et identités applicatives

Les [API des organisations](docs/api/organizations-api.md), des [clés API](docs/api/api-keys-api.md) et des [credentials appareil](docs/api/device-credentials-api.md) décrivent les permissions et les exemples HTTP. Le profil prod exige HTTPS. La limite locale des opérations sensibles se règle avec SECURITY_RATE_LIMIT_PER_MINUTE et la durée maximale des credentials avec SECURITY_CREDENTIAL_MAX_VALIDITY_DAYS.

Utiliser le profil dev pour Swagger. L’acceptation des invitations reste désactivée en attendant la vérification des adresses e-mail. Les projets existants sont rattachés à un espace personnel lors de la [migration V11](docs/database/tenant-migration.md).

## Observabilité

Le profil Compose optionnel démarre Prometheus, Grafana, Alertmanager et Jaeger :

```sh
docker compose --profile observability up -d
```

Définir auparavant `OBSERVABILITY_SCRAPE_TOKEN` et `GRAFANA_ADMIN_PASSWORD` dans le fichier local. Le serveur Java doit recevoir le même `OBSERVABILITY_SCRAPE_TOKEN`, avec `TRACING_ENABLED=true` pour envoyer les traces. Prometheus scrape `http://host.docker.internal:8080/actuator/prometheus`.

| Interface | URL locale |
|---|---|
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 (port `GRAFANA_PORT`) |
| Jaeger | http://localhost:16686 |
| Alertmanager | http://localhost:9093 |

Les six tableaux de bord et la source Prometheus sont provisionnés automatiquement. Les ports sont liés à la boucle locale. Le [guide d’observabilité](docs/features/monitoring-observability.md) décrit les métriques, les SLO, les alertes et les runbooks. Le endpoint métriques refuse les JWT et clés API : seul le jeton d’infrastructure est accepté.
