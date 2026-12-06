# Autorisation HTTP

Les deux POST d’authentification et GET /actuator/health sont publics. GET /api/v1/auth/me exige un JWT. Swagger et OpenAPI sont accessibles avec le profil dev. Les quatre routes de projets exigent aussi un JWT et appliquent leur [contrôle de propriété](project-authorization.md). Les quatre routes d’appareils exigent aussi un JWT et le [contrôle projet et appareil](device-authorization.md). Les trois routes des collections exigent aussi un JWT et le [contrôle projet et collection](collection-authorization.md). Les lectures de documents appliquent aussi le [contrôle projet, collection et document](document-authorization.md). Le POST Push applique aussi le [contrôle projet, appareil et collection](sync-authorization.md). Les autres routes sont refusées par défaut. Les rôles deviennent ROLE_USER et ROLE_ADMIN. La future autorisation sur les projets dépendra d’une politique explicite.

```mermaid
flowchart LR
    HTTP --> CORS --> Bearer[OAuth2 Resource Server] --> Policy[Politique des routes]
    Policy --> Controller
    Bearer --> Errors[Réponses ProblemDetail]
    Policy --> Errors
```

L’API utilise des en-têtes Bearer et des sessions stateless. CSRF est désactivé pour ce mode de transmission et doit être réévalué en cas de cookies d’authentification. CORS accepte les origines configurées dans CORS_ALLOWED_ORIGINS, GET, POST et PATCH, et les en-têtes Authorization et Content-Type. Le partage avec credentials est désactivé. En développement, localhost:5173 est l’origine par défaut en l’absence de variable.
