# Autorisation par propriétaire

CurrentUserService extrait sub du JWT validé par Spring Security et charge le compte correspondant. Un compte supprimé reçoit un 401. Le rôle ADMIN est soumis au même contrôle de propriété.

```mermaid
flowchart TD
    Request[Requête Bearer] --> Jwt{JWT validé}
    Jwt -->|Non| Unauthorized[401]
    Jwt -->|Oui| Account{Compte du sujet présent}
    Account -->|Non| Unauthorized
    Account -->|Oui| Scope[Requête SQL filtrée par owner_id]
    Scope -->|Projet absent ou inaccessible| Missing[404]
    Scope -->|Projet autorisé| Return[Accepter la lecture ou la modification]
```

ProjectAccessService exige une transaction et recherche par identifiant de projet et propriétaire courant. Il centralise la règle pour les futures ressources des projets. Un même détail public 404 couvre les projets absents et ceux d’un autre propriétaire afin de limiter la divulgation. Tous les chemins d’accès individuel appliquent ce filtre pour prévenir BOLA et IDOR.

Le filtre owner_id est appliqué en SQL pour la liste, ses totaux et les accès individuels. L’index existant peut servir au filtrage. Les réponses se limitent aux métadonnées et à l’UUID du propriétaire. La politique de sécurité autorise explicitement les quatre routes et le preflight PATCH pour les origines configurées.
