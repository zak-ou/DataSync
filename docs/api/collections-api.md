# API des collections

Préfixe `/api/v1/projects/{projectId}/collections`. Les appels exigent un Bearer JWT du propriétaire.

| Méthode et suffixe | Entrée | Succès |
|---|---|---|
| POST | Objet JSON qui contient uniquement name | 201 avec Location et CollectionResponse |
| GET | page et size | 200 avec PageResponse |
| GET /{collectionId} | UUID de la collection | 200 avec CollectionResponse |

CollectionResponse contient id, projectId, name, createdAt et updatedAt. Le nom doit correspondre à `^[a-z][a-z0-9_]{0,99}$`. La valeur est validée telle quelle. Les majuscules, espaces, tirets, barres obliques et noms qui commencent par un chiffre sont refusés.

```json
{"name":"products_v2"}
```

La page commence à 0, la taille par défaut vaut 20 et le maximum vaut 100. Le tri est fixé sur createdAt descendant puis id descendant. La réponse contient content, page, size, totalElements, totalPages, hasNext et hasPrevious. Les totaux portent sur le projet demandé.

Les réponses ProblemDetail utilisent 400 pour les entrées invalides, 401 pour l’identité absente ou invalide, 403 pour une route refusée par la politique générale, 404 pour le projet ou la collection absent ou inaccessible, 409 pour le nom déjà utilisé dans ce projet et 500 pour une erreur interne. Les détails SQL restent côté serveur.

En profil dev, la rubrique collections apparaît dans Swagger. Se connecter, transmettre le jeton via Authorize et essayer les exemples du [fichier HTTP](requests/collections.http).
