# Sécurité des clés API

Le préfixe public ds_sk_ suivi d’un UUID indexé identifie la ligne. Le suffixe contient 256 bits issus de SecureRandom. La base conserve SHA-256 du suffixe décodé et la vérification utilise MessageDigest.isEqual. La date d’expiration est finie, configurable côté serveur, et la révocation s’applique aux authentifications suivantes.

```mermaid
flowchart TD
    A[X-API-Key] --> B[Identifier la clé par son UUID]
    B --> C[Comparer le hash]
    C --> D[Vérifier expiration, révocation et organisation]
    D --> E[Principal SERVICE_ACCOUNT]
    E --> F[Vérifier projet et scope dans le service]
```

Un secret volé reste réutilisable jusqu’à échéance ou révocation. Utiliser TLS, des secrets distincts par intégration et une rotation documentée.
