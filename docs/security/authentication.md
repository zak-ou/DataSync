# Authentification des utilisateurs DataSync

L’inscription et la connexion concernent les développeurs qui utilisent DataSync. Les identités des applications clientes et des appareils seront définies séparément.

```mermaid
sequenceDiagram
    Client->>API: POST /auth/register
    API->>API: Valider et normaliser
    API->>PostgreSQL: Insérer utilisateur USER avec hash BCrypt
    PostgreSQL-->>API: Profil ou conflit sur email
    API-->>Client: 201 ou 409
```

```mermaid
sequenceDiagram
    Client->>API: POST /auth/login
    API->>AuthenticationManager: Identifiants
    AuthenticationManager->>PostgreSQL: Charger le compte
    AuthenticationManager->>AuthenticationManager: Vérifier BCrypt
    AuthenticationManager-->>API: Principal avec UUID, credentials effacés
    API-->>Client: JWT et profil, Cache-Control no-store
```

Le principal de connexion encapsule l’UUID, l’email, les autorités et le hash temporairement requis par DaoAuthenticationProvider. En mode Bearer, le principal est un Jwt validé. Le profil est relu à partir de son sub.
