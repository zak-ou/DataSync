# Reproduire la validation PostgreSQL

Depuis la racine, démarrer PostgreSQL avec `docker compose up -d --wait`. Charger les variables de `.env` selon le README et sélectionner Java 21. Les commandes PowerShell suivantes créent une base dédiée avec le propriétaire configuré, appliquent V1 à V7 avec le JAR en mode sans serveur HTTP et exécutent les contrôles SQL. Lancer ce bloc dans un terminal réservé aux tests.

```powershell
$testDb = 'datasync_schema_test_' + [guid]::NewGuid().ToString('N')
docker compose exec -T postgres createdb -U $env:DB_USERNAME $testDb
if ($LASTEXITCODE) { throw 'Échec de création de la base' }
$env:DB_NAME = $testDb
Push-Location datasync-server
try {
    .\mvnw.cmd clean verify
    if ($LASTEXITCODE) { throw 'Échec Maven' }
    java -jar target/datasync-server-0.1.0-SNAPSHOT.jar --spring.main.web-application-type=none
    if ($LASTEXITCODE) { throw 'Échec des migrations' }
} finally {
    Pop-Location
}
Get-Content -Raw datasync-server/src/test/resources/sql/validate_schema.sql |
    docker compose exec -T postgres psql -X -U $env:DB_USERNAME -d $testDb
if ($LASTEXITCODE) { throw 'Échec des contrôles SQL' }
```

Le script exige une base de test dédiée, utilise ON_ERROR_STOP et termine par ROLLBACK. Les tests négatifs utilisent des sous-transactions et vérifient le nom exact de la contrainte. Ils couvrent les tables, les UUID, deux structures JSONB, les enums, les doublons, les liens absents ou inter-projets, les versions, les tombstones et les curseurs. Les colonnes document_id du journal et des opérations acceptent un UUID avant création du document.

Pour contrôler le redémarrage, utiliser un terminal avec la configuration de développement, démarrer deux fois le serveur en l’arrêtant entre les lancements et comparer les résultats de la requête suivante. Les rangs 1 à 7 doivent être présents une seule fois avec success vrai. Vérifier également `GET /actuator/health`.

```sql
SELECT installed_rank, version, description, success, installed_on
FROM flyway_schema_history
ORDER BY installed_rank;
```

Hibernate vérifie les mappings au démarrage. Les [tests de persistance](../testing/persistence-test-scenarios.md) couvrent les écritures concurrentes. La résolution métier des conflits relève d’une phase ultérieure.
