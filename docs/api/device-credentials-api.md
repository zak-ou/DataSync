# API des credentials appareil

Sous /api/v1/projects/{projectId}/devices/{deviceId}/credentials.

| Méthode et suffixe | Identité | Résultat |
|---|---|---|
| POST | JWT et DEVICE_PROVISION, ou X-API-Key et devices:provision | 201. Corps expiresInDays et sharedProjectData à true |
| GET | JWT et DEVICE_MANAGE | 200. Métadonnées paginables |
| POST /{credentialId}/revoke | JWT et DEVICE_MANAGE | 204. Révoque le credential |

Le champ secret est renvoyé à l’émission avec Cache-Control no-store. Pour Push et Pull, utiliser Authorization: Device suivi d’une espace puis du secret. Inclure le deviceId correspondant dans la requête. Une différence renvoie 403 DEVICE_IDENTITY_MISMATCH. Une présentation ambiguë ou un secret expiré ou révoqué renvoie 401. [Exemples HTTP](requests/device-credentials.http).
