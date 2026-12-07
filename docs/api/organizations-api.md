# API des organisations

Tous les appels utilisent Authorization: Bearer avec un JWT de plateforme. Les listes paginées acceptent page et size. Les écritures sensibles enregistrent un événement d’audit.

| Méthode | Chemin à partir de /api/v1/organizations | Comportement |
|---|---|---|
| POST | / | Créer avec name, slug et description facultative |
| GET | / | Lister ses organisations |
| GET, PATCH | /{organizationId} | Lire ou modifier name et description |
| GET | /{organizationId}/members | Lister les membres |
| PATCH, DELETE | /{organizationId}/members/{memberId} | Changer role ou retirer le membre |
| POST | /{organizationId}/transfer-ownership | Transférer avec newOwnerUserId |
| POST, GET | /{organizationId}/invitations | Créer avec email et role, ou lister |
| POST | /{organizationId}/invitations/{invitationId}/revoke | Révoquer |
| POST | /invitations/accept | Contrat réservé. Renvoie 403 VERIFIED_EMAIL_REQUIRED |
| POST, GET | /{organizationId}/projects | Créer ou lister les projets |
| GET | /{organizationId}/audit-events | Filtrer par action, projectId, from et to |

Les créations utilisent 201. Les suppressions, révocations et transferts réussis utilisent 204. Un manque de permission renvoie 403. Un identifiant absent ou hors tenant renvoie 404. Un slug déjà employé renvoie 409. Les erreurs métier sont des ProblemDetail. [Exemples HTTP](requests/organizations.http).
