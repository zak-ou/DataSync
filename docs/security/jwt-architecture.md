# Jetons JWT

Générer une clé avec `openssl rand -base64 32` et définir JWT_SECRET dans l’environnement. La valeur est décodée et doit fournir au moins 32 octets aléatoires. Le démarrage exige la clé et une durée positive exprimable en secondes entières.

La signature HS256 repose sur Nimbus via JwtEncoder et JwtDecoder. Les claims sont iss (datasync-server), aud (datasync-platform), sub (UUID), roles (USER ou ADMIN), iat, exp et jti. Le TTL initial est de 15 minutes. La validation tolère un écart d’horloge de 15 secondes. Le contenu d’un JWT signé est lisible par le client. À expiration, se reconnecter.

```mermaid
sequenceDiagram
    Client->>ResourceServer: Authorization Bearer
    ResourceServer->>JwtDecoder: Valider signature HS256 et claims
    JwtDecoder-->>ResourceServer: JWT validé ou erreur 401
    ResourceServer->>API: Principal JWT et autorités ROLE_*
    API->>PostgreSQL: Charger le profil par sub
```
