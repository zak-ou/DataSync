# Phase 7 · Gestion des appareils

Un propriétaire peut inscrire, lister, consulter et renommer les appareils d’un projet via `/api/v1/projects/{projectId}/devices`. Les routes POST et GET s’appliquent à la collection. Les routes GET et PATCH individuelles ajoutent `/{deviceId}`.

## Code et contrats

| Emplacement | Changements |
|---|---|
| device.controller | DeviceController, codes HTTP, Location et contrat bearerAuth |
| device.dto | RegisterDeviceRequest, UpdateDeviceRequest, DeviceResponse et DeviceRequestFields |
| device.mapper et device.service | DeviceMapper et DeviceService |
| Classes existantes modifiées | Device et SecurityConfig |
| Tests | DeviceServiceTest, DeviceIntegrationTest et assertion de route fermée actualisée dans ProjectIntegrationTest |
| Documentation | Guides fonctionnel, d’identité et d’autorisation, contrat et requêtes HTTP, README et roadmap |

Le service réutilise DeviceRepository, ProjectAccessService, CurrentUserService via le contrôle de propriété, PageResponse et la gestion centrale de ProblemDetail. La liste et le détail sont lus en transaction. Les écritures relisent les valeurs persistées pour retourner les horodatages à la précision PostgreSQL. Le schéma Flyway existant couvre les contraintes.

Le serveur génère l’UUID et déduit registeredBy à partir du projet dont le propriétaire vient d’être authentifié. La plateforme déclarée et les rattachements restent stables. Le corps d’inscription accepte uniquement name et platform. Le PATCH accepte uniquement name. Les recherches individuelles filtrent par UUID et projet, après le contrôle du propriétaire. La règle s’applique aussi à ADMIN et aux projets distincts d’un même compte.

lastSyncAt vaut null à l’inscription. Le renommage écrit le nom et son audit. Les renommages simultanés du même appareil suivent la dernière écriture appliquée. Une nouvelle inscription crée un nouvel appareil, même si les noms correspondent. Le futur SDK aura besoin d’un enrôlement et de credentials dédiés.

## Scénarios

Cinq tests unitaires couvrent la création, le mapping, le propriétaire, la pagination, les absences et la conservation des métadonnées. Sept tests d’intégration couvrent les cinq plateformes, les UUID uniques, Location, les compteurs isolés, les projets étrangers et ceux du même propriétaire, la validation des champs et paramètres, les JWT absents ou invalides et la conservation de lastSyncAt. Les JWT usuels proviennent du vrai endpoint login. La valeur non nulle de lastSyncAt est injectée par SQL uniquement dans la fixture.

La première suite a révélé que le test de la phase 6 utilisait encore /devices pour vérifier le refus d’une route imbriquée. Il vérifie désormais /collections, qui reste fermée à ce stade.

## Vérifications locales

| Commandes exécutées | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation réussie sous Java 21 |
| `.\mvnw.cmd -B -ntp test` | 65 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| `.\mvnw.cmd -B -ntp clean verify` | 65 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 sain |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Serveur dev démarré sur 127.0.0.1:8082, avec une base dédiée et une clé JWT de session |
| `Invoke-WebRequest` | Inscription Android et iOS 201, liste, détail et PATCH 200, mauvais couple projet/appareil 404, liste anonyme 401 |
| `curl.exe` et `Invoke-WebRequest` | Actuator UP, Swagger et OpenAPI 200. Les quatre opérations déclarent bearerAuth et le schéma d’inscription publie les cinq plateformes |
| `psql -c EXPLAIN` | Le plan de la liste filtrée utilise idx_devices_project puis trie et limite les lignes |

Les ports 8080 et 8081 étaient occupés par les instances des phases précédentes. Le SQL observé applique le filtre de projet, l’ordre et la pagination avant de retourner les appareils. Le détail filtre par les deux UUID. Le renommage écrit uniquement name et updated_at. Les parcours vérifiés ne chargent ni documents ni opérations de synchronisation. Le plan de la base de vérification ne mesure pas la performance en production.

## Suite

La phase suivante ajoutera les collections. Le futur moteur utilisera l’UUID de l’installation avec une authentification indépendante, vérifiera les associations projet, appareil et collection et définira quand mettre à jour lastSyncAt. Voir le [guide d’identité](../architecture/device-identity.md).
