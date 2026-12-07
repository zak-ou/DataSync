# API des clés

Sous /api/v1/projects/{projectId}, avec un JWT de plateforme et les permissions clés.

| Méthode | Chemin | Résultat |
|---|---|---|
| POST | /api-keys | 201. Corps name, scopes et expiresInDays. Le secret figure dans secret |
| GET | /api-keys | 200. Métadonnées paginables avec page et size |
| POST | /api-keys/{keyId}/revoke | 204. Révoque la clé ou confirme une révocation précédente |

Les scopes disponibles sont sync:push, sync:pull et devices:provision. Présenter une clé seule dans X-API-Key. Une clé invalide, expirée ou révoquée produit 401. Un scope manquant produit 403. Un projet hors périmètre produit 404. [Exemples HTTP](requests/api-keys.http).
