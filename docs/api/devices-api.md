# API des appareils

Le préfixe est `/api/v1/projects/{projectId}/devices`. Les appels exigent un Bearer JWT du propriétaire.

| Méthode et suffixe | Entrée | Succès |
|---|---|---|
| POST | name et platform | 201 avec Location |
| GET | page et size | 200 avec PageResponse |
| GET /{deviceId} | UUID de l’appareil | 200 avec DeviceResponse |
| PATCH /{deviceId} | name | 200 avec DeviceResponse |

Les noms sont nettoyés, obligatoires et limités à 100 caractères. POST accepte les plateformes ANDROID, IOS, WEB, DESKTOP et OTHER. PATCH exige un nom textuel valide. Les deux écritures rejettent toute propriété supplémentaire.

Exemple de création

```json
{"name":"Warehouse Tablet 01","platform":"ANDROID"}
```

Exemple de renommage

```json
{"name":"Warehouse Tablet — Sector A"}
```

DeviceResponse contient id, projectId, name, platform, registeredBy, lastSyncAt, createdAt et updatedAt. lastSyncAt est initialement null. PageResponse fournit content, page, size, totalElements, totalPages, hasNext et hasPrevious. Le tri est fixé sur createdAt descendant puis id descendant. Les pages commencent à 0, la taille par défaut vaut 20 et le maximum vaut 100.

Les erreurs ProblemDetail utilisent 400 pour les entrées invalides, 401 pour l’identité absente ou invalide, 403 pour une route refusée par la politique générale, 404 pour le projet ou l’appareil absent ou inaccessible et 500 pour une erreur interne.

Dans Swagger en profil dev, se connecter via /api/v1/auth/login, saisir accessToken avec Authorize, créer un projet puis appeler les routes des appareils. Voir les [requêtes HTTP](requests/devices.http).
