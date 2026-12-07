# Identités

| Identité | Preuve | Autorisation |
|---|---|---|
| PLATFORM_USER | Authorization Bearer JWT | Membership courante et permission |
| SERVICE_ACCOUNT | X-API-Key | Projet et scopes explicites |
| DEVICE | Authorization Device | Projet, appareil et Push/Pull |

Spring Security rejette la présentation simultanée de mécanismes. Les secrets applicatifs sont relus côté serveur à chaque authentification. Le JWT de plateforme reste stateless et valide jusqu’à son expiration. Une modification de membership bloque l’accès tenant dès la prochaine vérification.
