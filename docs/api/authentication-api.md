# API d’authentification

| Méthode et route | Corps ou accès | Réponse |
|---|---|---|
| POST /api/v1/auth/register | name, email, password | 201 avec id, name, email, role et createdAt |
| POST /api/v1/auth/login | email, password | 200 avec accessToken, tokenType, expiresIn en secondes et user |
| GET /api/v1/auth/me | Authorization avec Bearer | 200 avec le profil |

Les propriétés JSON inconnues des deux requêtes sont ignorées. Le rôle initial vient du modèle serveur. Les erreurs utilisent application/problem+json. Les statuts incluent 400 pour les entrées invalides, 401 pour l’authentification, 403 pour l’autorisation, 404 si le profil a disparu, 409 pour le doublon, 413 pour un corps trop grand et 500 pour une erreur interne.

Avec le profil dev, ouvrir /swagger-ui/index.html et consulter /v3/api-docs. Inscrire un utilisateur, se connecter, copier accessToken dans Authorize puis appeler /me. Le [fichier HTTP](requests/auth.http) reproduit ce parcours.
