# Cycle de vie

Un conflit naît PENDING ou AUTO_RESOLVED. Un propriétaire peut résoudre ou abandonner un conflit en attente. Une décision terminale fige le résultat. Le conflit conserve les versions et snapshots initiaux après une résolution.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    [*] --> AUTO_RESOLVED
    PENDING --> MANUALLY_RESOLVED
    PENDING --> DISMISSED
```

L'UUID de résolution et son empreinte sont persistés dans la ligne terminale. Un retry identique restitue les champs persistés. Un UUID utilisé avec une autre requête est refusé. Un échec avant commit laisse la demande réessayable.
