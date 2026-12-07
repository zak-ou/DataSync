# Transactions de résolution

Le conflit automatique verrouille le document après la réservation de l'opération. Une mutation utilise le curseur de ChangeLog existant avant le commit commun avec l'audit. Une résolution manuelle verrouille le conflit avant le document, puis le compteur si nécessaire. Une contrainte d'unicité protège aussi l'identifiant de résolution entre conflits distincts.

```mermaid
sequenceDiagram
    Push->>DB: Verrouiller la version actuelle et appliquer la stratégie
    Push->>DB: Flusher le document et journaliser
    Push->>DB: Enregistrer conflit et résultat idempotent
    Push->>DB: COMMIT
```

```mermaid
sequenceDiagram
    Owner->>API: Résoudre avec version et identifiant
    API->>DB: Verrouiller le conflit
    API->>DB: Vérifier le fingerprint ou verrouiller le document
    API->>DB: Appliquer puis valider les écritures nécessaires
    API-->>Owner: Résultat figé
```

```mermaid
sequenceDiagram
    A->>DB: Verrouiller le conflit
    B->>DB: Attendre le verrou
    A->>DB: Valider une décision terminale
    DB-->>B: Lire le statut terminal
    B-->>Client: Replay identique ou HTTP 409
```

```mermaid
sequenceDiagram
    Device->>Push: Mutation concurrente
    Push->>Engine: Résoudre sur version verrouillée
    Engine->>ChangeLog: Écrire si mutation effective
    Reader->>Pull: Demander les événements suivants
    Pull-->>Reader: Snapshot validé par curseur
```
