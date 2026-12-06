# API des projets

Toutes les routes exigent `Authorization: Bearer <access_token>`. Les réponses d’un projet contiennent id, name, description, ownerId, createdAt et updatedAt.

| Méthode et route | Entrée | Succès |
|---|---|---|
| POST /api/v1/projects | name et description facultative | 201 avec Location et le projet |
| GET /api/v1/projects | page et size | 200 avec content, page, size, totalElements, totalPages, hasNext et hasPrevious |
| GET /api/v1/projects/{projectId} | UUID du projet | 200 avec le projet |
| PATCH /api/v1/projects/{projectId} | name, description ou les deux | 200 avec le projet modifié |

Le nom est nettoyé, obligatoire et limité à 100 caractères. La description est limitée à 500 caractères. POST ignore les propriétés supplémentaires conformément aux DTO d’authentification. Un champ ownerId fourni par le client est ignoré lors de la création.

PATCH rejette un objet vide et toute propriété autre que name ou description. Un champ absent conserve sa valeur. Une description nulle l’efface. Un nom nul ou vide est invalide.

L’index de page commence à 0, la taille vaut 20 par défaut et peut aller de 1 à 100. Le tri est fixé sur createdAt descendant puis id descendant. Les totaux portent sur les projets du compte. Une page au-delà du dernier résultat est vide.

Les erreurs ProblemDetail renvoient 400 pour les entrées invalides, 401 pour l’identité absente ou invalide, 403 pour une route refusée par la politique générale, 404 lorsque le projet est absent ou inaccessible et 500 pour une erreur interne.

Dans Swagger en profil dev, se connecter via /api/v1/auth/login, saisir accessToken avec Authorize et utiliser les quatre routes. Voir le [fichier HTTP](requests/projects.http).
