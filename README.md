# DataSync

DataSync est une plateforme Offline First destinée aux applications qui doivent rester utilisables pendant les coupures réseau. À terme, le SDK enregistrera localement les opérations et les synchronisera avec le serveur au retour de la connexion.

```text
Application → SDK Flutter → SQLite + Outbox → moteur de synchronisation → API REST → serveur → PostgreSQL
```

La phase 2 définit le modèle JPA. Pour vérifier ce modèle avant les migrations, exécuter `.\mvnw.cmd "-Dtest=DataModelTests" test` depuis le module (Bash : `bash mvnw -Dtest=DataModelTests test`). Le démarrage, le test de contexte et le packaging avec tous les tests nécessitent les tables prévues en phase 3. Le [rapport de validation](docs/reports/phase-02-data-modeling.md) détaille les résultats. Voir aussi la [roadmap](docs/roadmap.md) et le [contexte produit](docs/project-context.md).

## Organisation

- `datasync-server/` contient le module Maven, son wrapper, les sources Java et le test de contexte.
- `datasync-server/src/main/resources/` contient les profils Spring et le dossier des migrations Flyway.
- `compose.yaml` définit PostgreSQL 17 et son volume persistant.
- `.env.example` fournit les valeurs locales à adapter. `AGENTS.md` décrit les conventions du dépôt.

## Démarrage local

Installer un JDK 21, Git et Docker avec Compose. Démarrer le moteur Docker. Le wrapper télécharge Maven au premier lancement. À la racine, copier `.env.example` vers `.env` et remplacer `change_me` par un mot de passe local avant la première initialisation du volume. Conserver des valeurs simples sans espaces ni métacaractères shell pour utiliser les commandes ci-dessous.

```sh
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

Compose lit automatiquement le fichier `.env`. Pour Spring Boot et les tests Maven, transmettre ces mêmes valeurs au processus. Utiliser une base locale dédiée au développement.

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

**IntelliJ IDEA** — importer `datasync-server/pom.xml`, sélectionner le JDK 21 puis créer une configuration Application pour `com.datasync.DataSyncApplication`. Dans *Environment variables*, saisir les six variables de `.env` et `SPRING_PROFILES_ACTIVE=dev`. Renseigner les mêmes variables pour les tests lancés depuis l’IDE.

## Vérification

Dans un second terminal, exécuter `curl http://localhost:8080/actuator/health` (adapter le port si nécessaire). La réponse attendue est `{"status":"UP"}`. Le test de contexte interroge PostgreSQL via JDBC et vérifie l’absence de migrations Flyway en attente. Flyway peut créer sa table technique d’historique dès le premier démarrage. Hibernate valide le schéma.

Le JAR exécutable est produit dans `datasync-server/target/`. Arrêter le serveur avec Ctrl+C et PostgreSQL avec `docker compose stop` depuis la racine. Le volume conserve les données.
