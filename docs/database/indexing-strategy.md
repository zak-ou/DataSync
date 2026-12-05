# Index PostgreSQL

| Index explicite | Accès couvert |
|---|---|
| idx_projects_owner | Projets d’un propriétaire |
| idx_devices_project | Appareils rattachés au projet |
| idx_devices_registered_by | Appareils enregistrés par un utilisateur |
| idx_documents_collection | Documents d’une collection, tombstones compris |
| idx_sync_operations_device | Opérations d’un appareil |
| idx_sync_operations_collection | Opérations d’une collection |
| idx_sync_operations_project_status | Opérations du projet, avec filtrage facultatif sur le statut |
| idx_change_log_collection | Événements référençant une collection, contrôles de clé étrangère |

Les sept clés primaires indexent les UUID. L’index unique uk_user_email couvre les recherches par email canonique. uk_collection_project_name permet de lister les collections par projet ou d’en chercher une par nom. uk_devices_id_project et uk_collections_id_project servent de cibles aux clés étrangères composites. uk_change_log_project_cursor couvre les parcours ordonnés `WHERE project_id = ? AND cursor > ? ORDER BY cursor LIMIT ?`.

Les colonnes JSONB servent actuellement à la persistance. L’ajout d’un GIN attend une requête réelle sur leur contenu et une mesure du coût en lecture et en écriture.
