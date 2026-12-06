# Phase 5 · Authentification et sécurité

Le module serveur fournit l’inscription, la connexion et le profil des utilisateurs de la plateforme. L’inscription écrit un compte USER dans PostgreSQL. La connexion vérifie BCrypt via DaoAuthenticationProvider et signe un JWT HS256. Le profil est déterminé par le sujet du jeton validé.

## Fichiers et dépendances

| Emplacement | Contenu |
|---|---|
| auth.controller, auth.dto, auth.mapper, auth.service | AuthController, AuthBodyLimit, RegisterRequest, LoginRequest, AuthResponse, UserResponse, UserMapper et AuthService |
| security.config, security.jwt | SecurityConfig, JwtConfig, JwtProperties et JwtService |
| security.principal, security.service | DataSyncPrincipal et CustomUserDetailsService |
| common.exception | ApiErrors, DuplicateEmailException et SecurityErrors |
| config | OpenApiConfig |
| Tests | AuthServiceTest, JwtServiceTest, AuthIntegrationTest et adaptation de DataSyncApplicationTests |
| Configuration | POM, application.yml, application-dev.yml et .env.example |
| Documentation | README, ADR-008, guides de sécurité, API et requêtes HTTP |

Le POM ajoute les starters Spring Security et OAuth2 Resource Server, Spring Security Test et Springdoc OpenAPI 2.10.1. La version Springdoc suit la [matrice Spring Boot 3.5](https://springdoc.org/v2/faq.html).

## Politique de sécurité

Les POST register et login et le GET health sont publics. GET me exige un Bearer valide. Les autres routes sont refusées par défaut. Swagger est exposé avec le profil dev. BCrypt utilise le coût 12 et la limite de 72 octets UTF-8. Les JWT expirent après 15 minutes avec une tolérance de 15 secondes. La clé provient de JWT_SECRET en Base64 et le code vérifie qu’elle représente au moins 32 octets.

Les sessions sont stateless. CSRF est désactivé pour l’authentification par en-tête. Les origines CORS sont configurables, avec GET et POST, Authorization et Content-Type. Le partage avec credentials est désactivé. Les requêtes d’authentification sont limitées à 16 Kio.

Les scénarios de test couvrent les identifiants, les mots de passe, les doublons, les inscriptions concurrentes, les claims et les signatures, les erreurs, le profil et les règles d’accès.

## Validation exécutée

| Commande ou vérification | Résultat |
|---|---|
| `.\mvnw.cmd -B -ntp clean compile` | Compilation Java 21 réussie |
| `.\mvnw.cmd -B -ntp test` | 37 tests réussis avant l’ajout de la vérification du rôle ADMIN |
| `.\mvnw.cmd -B -ntp clean verify` | 38 tests réussis, 0 échec, 0 erreur, 0 ignoré. JAR exécutable produit |
| `docker compose up -d` et `docker compose ps` | PostgreSQL 17 sain sur le port local 5433 |
| `.\mvnw.cmd -B -ntp spring-boot:run` | Serveur dev démarré sur le port 8080, sur une base de vérification dédiée avec clé de session générée |
| `Invoke-WebRequest` sur register, login, me, health, Swagger et OpenAPI | Respectivement 201, 200, 200, 200 avec UP, 200 et 200. Me sans jeton renvoie 401 |

Les tests d’intégration passent par les filtres réels. Deux inscriptions simultanées produisent un 201 et un 409. Un compte inscrit avec le champ role=ADMIN reste USER. Les jetons expirés, altérés ou avec un issuer ou une audience incorrects renvoient 401. Une route de test dédiée refuse USER et accepte ADMIN. La documentation OpenAPI expose le schéma bearerAuth. Un appel de connexion a pris environ 1,3 seconde sur cette machine pendant la validation. Cette mesure inclut la requête HTTP et ne dimensionne pas un déploiement.

## Ajustements durant la validation

Docker Desktop a été démarré et le JDK 21 a été réextrait depuis son archive locale après un échec lié à des fichiers manquants. Les premières assertions comparaient strictement un horodatage Java et sa représentation PostgreSQL à la microseconde. Elles vérifient désormais l’identité du profil. Le test JWT lit l’issuer textuel comme une chaîne.

## Suite

HTTPS, la limitation du débit et la gestion du cycle de vie des jetons doivent être définis avant l’exposition publique. Les risques et les limites sont décrits dans le [guide de sécurité](../security/security-limitations.md). La phase suivante traite l’autorisation sur les projets.
