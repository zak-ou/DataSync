# Matrice des permissions

| Capacité plateforme | OWNER | ADMIN | DEVELOPER | VIEWER |
|---|---|---|---|---|
| Lire organisation, membres, projets, appareils, collections, documents et conflits | Oui | Oui | Oui | Oui |
| Gérer appareils et collections, provisionner un appareil | Oui | Oui | Oui | |
| Push, Pull et résolution manuelle | Oui | Oui | Oui | |
| Modifier l’organisation, créer ou modifier un projet, configurer les conflits | Oui | Oui | | |
| Consulter l’audit, lire et gérer les clés API | Oui | Oui | | |
| Inviter ou gérer ADMIN | Oui | | | |
| Inviter ou gérer DEVELOPER et VIEWER | Oui | Oui | | |
| Transférer la propriété avec connexion récente | Oui | | | |

Un rôle global de plateforme ne donne aucune permission tenant. Une clé API expose exclusivement les scopes inclus. Les credentials appareils donnent SYNC_PUSH et SYNC_PULL pour leur appareil.
