# Membres et invitations

Une personne peut détenir un rôle différent dans chaque organisation. Un changement de rôle ou un retrait s’applique aux prochaines requêtes, même avec un JWT émis auparavant.

OWNER peut gérer ADMIN, DEVELOPER et VIEWER. ADMIN peut gérer DEVELOPER et VIEWER. Le transfert est réservé à OWNER avec un JWT issu d’une connexion datant de cinq minutes au plus. L’ancien OWNER devient ADMIN.

Les invitations sont valables 48 heures. La réponse dev peut afficher le jeton une seule fois. L’acceptation renvoie VERIFIED_EMAIL_REQUIRED en attendant une preuve de possession de l’adresse.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> REVOKED: Révocation
    PENDING --> Expired: expiresAt atteint
    PENDING --> ACCEPTED: Vérification email requise avant activation
```

```mermaid
flowchart LR
    U[Utilisateur] --> M1[Membership OWNER]
    U --> M2[Membership VIEWER]
    M1 --> A[Organisation A]
    M2 --> B[Organisation B]
```
