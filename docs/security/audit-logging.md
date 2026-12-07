# Audit des actions sensibles

Les actions réussies sont inscrites dans leur transaction métier. Les erreurs d’authentification et refus d’autorisation sont émis dans les journaux applicatifs avec des codes fixes. Les événements excluent les clés, tokens et snapshots. L’API est en lecture seule, filtrée par organisation, action, projet et période.

Un accès privilégié à la base peut modifier les événements. Exporter les journaux et définir une politique de conservation avant d’utiliser ces événements comme preuve indépendante.
