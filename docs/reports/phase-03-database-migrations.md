# Phase 3 · Schéma physique et migrations

Les sept migrations Flyway installent le schéma métier sur PostgreSQL 17.12. La base de développement et la base initialement vide `datasync_schema_test_1796477226126` ont atteint V7. Le volume existant a été conservé.

## Inventaire vérifié

| Fichier | Table | Contraintes |
|---|---|---|
| V1__create_users.sql | users | `pk_users`, `uk_user_email`, `ck_users_role`, `ck_users_name`, `ck_users_email` |
| V2__create_projects.sql | projects | `pk_projects`, `fk_projects_owner`, `ck_projects_name` |
| V3__create_devices.sql | devices | `pk_devices`, `fk_devices_project`, `fk_devices_registered_by`, `uk_devices_id_project`, `ck_devices_name`, `ck_devices_platform` |
| V4__create_collections.sql | collections | `pk_collections`, `fk_collections_project`, `uk_collection_project_name`, `uk_collections_id_project`, `ck_collections_name` |
| V5__create_documents.sql | documents | `pk_documents`, `fk_documents_collection`, `ck_documents_version`, `ck_documents_data_object` |
| V6__create_sync_operations.sql | sync_operations | `pk_sync_operations`, `fk_sync_operations_project`, `fk_sync_operations_device_project`, `fk_sync_operations_collection_project`, `ck_sync_operations_type`, `ck_sync_operations_status`, `ck_sync_operations_base_version`, `ck_sync_operations_result_version`, `ck_sync_operations_processed`, `ck_sync_operations_payload` |
| V7__create_change_log.sql | change_log | `pk_change_log`, `fk_change_log_project`, `fk_change_log_collection_project`, `uk_change_log_project_cursor`, `ck_change_log_cursor`, `ck_change_log_version`, `ck_change_log_operation_type`, `ck_change_log_snapshot` |

Le catalogue PostgreSQL indique 7 clés primaires, 10 clés étrangères, 5 contraintes uniques et 19 CHECK. Les 20 index métier comprennent 12 index de clés primaires ou uniques et les 8 index de recherche détaillés dans la [stratégie d’indexation](../database/indexing-strategy.md).

## Ajustements du modèle

SyncOperation est la seule entité modifiée. Son constructeur reprend le projet de l’appareil. Les trois associations écrivent chacune une colonne. PostgreSQL impose le projet commun à l’appareil, à l’opération et à la collection par deux clés étrangères composites. La collection du journal fait l’objet du même contrôle. Les longueurs des enums (16), du code d’erreur (64) et la colonne registered_by_id suivent les mappings réels. L’email canonique permet une unicité sur une seule clé. Les UUID et les horodatages viennent de l’application. Les contraintes conditionnelles des opérations correspondent au dictionnaire.

## Exécution et résultats

| Commande ou contrôle exécuté | Résultat |
|---|---|
| `docker compose config --quiet`, `docker compose up -d`, `docker compose ps` | Configuration valide, PostgreSQL sain sur 127.0.0.1:5433 |
| `docker compose exec -T postgres createdb` puis `.\mvnw.cmd -B -ntp clean verify` sur la nouvelle base | V1 à V7 appliquées. 6 tests réussis, aucune erreur, aucun test ignoré. JAR produit sous Java 21 |
| `psql -X` avec validate_schema.sql sur cette base dédiée | Les 12 scénarios demandés passent, notamment les doublons, les enums, la cohérence inter-projets en insertion et mise à jour, les objets JSONB et les tombstones. ROLLBACK final. Aucun utilisateur ni document de test persistant |
| `.\mvnw.cmd -B -ntp spring-boot:run` sur la base de développement | V1 à V7 installées. Hibernate initialise EntityManagerFactory en mode validate. Le test de contexte de phase 2 est débloqué |
| `spring-boot:stop` puis `spring-boot:start` sur une instance de contrôle utilisant la même base | Au nouveau démarrage, Flyway signale que le schéma est à jour. L’historique conserve sept rangs réussis avec les dates de la première installation |
| `curl.exe -fsS http://localhost:8080/actuator/health` | `{"status":"UP"}` sur le serveur de développement de phase 3 |

Le port 8080 était occupé par le serveur de phase 1. Il a été remplacé par le serveur de phase 3. Le contrôle de redémarrage a utilisé un port HTTP éphémère. Le JDK de travail manquait des fichiers de gestion JMX nécessaires au plugin Maven de démarrage et d’arrêt. Ils ont été extraits de l’archive locale du même JDK.

## Suite

La [procédure de validation](../database/schema-validation.md) permet de reproduire les contrôles. Les futurs tests de persistance devront vérifier notamment deux mises à jour JPA concurrentes d’un document. La sémantique du traitement idempotent et l’allocation transactionnelle de curseurs par projet restent à développer dans les phases prévues.
