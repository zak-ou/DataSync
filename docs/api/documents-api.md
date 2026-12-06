# API des documents

Le préfixe est `/api/v1/projects/{projectId}/collections/{collectionId}/documents`. Les deux routes exigent le JWT du propriétaire.

| Route | Paramètres | Réponse |
|---|---|---|
| GET sur le préfixe | UUID du projet et de la collection, page et size | 200 avec une page de documents actifs |
| GET /{documentId} | Trois UUID | 200 avec le document actif |

Le tri est fixé sur createdAt descendant puis id descendant. Les pages commencent à 0, la taille par défaut vaut 20 et le maximum vaut 50. La pagination sert à la consultation. La future synchronisation utilisera le curseur du journal.

Le contrat DocumentResponse renvoie id, collectionId, data, version, deleted, createdAt et updatedAt. deleted vaut false dans ces réponses. Exemples de data admises

```json
{"name":"Keyboard","price":350,"stock":20}
```

```json
{"title":"Inspect","completed":false,"tags":["field"],"metadata":{"priority":"HIGH"}}
```

Un paramètre invalide produit 400, un jeton absent ou invalide 401, une route non autorisée 403 et une ressource absente, supprimée ou inaccessible 404. Les erreurs internes produisent 500 avec ProblemDetail.

## Jeu de données de démonstration

Sur une base PostgreSQL locale jetable dont le nom commence par `datasync_document_smoke_`, créer d’abord le projet et la collection via l’API. Remplacer l’UUID de collection ci-dessous par celui retourné à la création. Utiliser un UUID différent pour une seconde exécution.

```sql
DO $seed$
BEGIN
    IF NOT starts_with(current_database(), 'datasync_document_smoke_') THEN
        RAISE EXCEPTION 'Use an isolated document smoke database';
    END IF;
    INSERT INTO documents (id, collection_id, data, created_at, updated_at)
    VALUES ('550e8400-e29b-41d4-a716-446655440000',
            '00000000-0000-0000-0000-000000000001',
            '{"name":"Keyboard","stock":20}'::jsonb, now(), now());
END
$seed$;
```

Utiliser le [fichier HTTP](requests/documents.http) ou Swagger avec le profil dev.
