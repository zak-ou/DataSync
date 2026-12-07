# Sécurité de l’observabilité

Le endpoint Prometheus est global et ne représente aucun tenant. Il est protégé par un secret d’infrastructure distinct des identités applicatives.

## Jeton de scrape

- `OBSERVABILITY_SCRAPE_TOKEN` est obligatoire pour activer `/actuator/prometheus`.
- Le client présente `Authorization: Bearer <jeton>`.
- Le filtre compare des empreintes SHA-256 avec `MessageDigest.isEqual`, à temps constant.
- Un jeton vide, blanc ou absent désactive l’endpoint : échec fermé, aucun accès anonyme.
- Les JWT, clés API et credentials appareil sont refusés sur cet endpoint.
- Après validation, l’en-tête `Authorization` est masqué au filtre JWT aval. Le jeton d’infrastructure n’est jamais interprété comme un JWT.
- Le jeton n’est jamais journalisé, retourné par l’API ou écrit dans le dépôt.

Dans Compose, le service `observability-token` écrit le secret dans un volume partagé avec Prometheus. Le serveur Java lit la variable d’environnement correspondante. Faire tourner le jeton exige de redémarrer le serveur et Prometheus.

## Surface réseau

| Service | Exposition locale | Recommandation |
|---|---|---|
| Actuator | port applicatif | HTTPS en prod, jamais public sans proxy authentifié |
| Prometheus | `127.0.0.1:9090` | Réseau d’administration uniquement |
| Grafana | `127.0.0.1:3000` | Authentification obligatoire, SSO en production |
| Alertmanager | `127.0.0.1:9093` | Réseau d’administration uniquement |
| Jaeger | `127.0.0.1:16686` et OTLP | Jamais exposé publiquement sans authentification |

Les bindings `127.0.0.1` de Compose limitent l’accès à la machine hôte. En production, placer la pile derrière un reverse proxy, un VPN ou un réseau privé.

## Secrets

- `GRAFANA_ADMIN_PASSWORD` et `OBSERVABILITY_SCRAPE_TOKEN` vivent dans l’environnement local ou un coffre-fort.
- `.env.example` ne contient que des placeholders vides.
- Le volume `observability_secrets` est lisible en lecture seule par Prometheus.
- Les fichiers de provisioning Grafana sont montés en lecture seule.
- Ne jamais activer `server.error.include-message` ou `include-stacktrace` en prod.

## Données personnelles

Les métriques n’exposent aucun UUID, courriel, jeton ou adresse IP applicative. Les journaux structurés sont corrélés par `requestId`, mais ne contiennent ni corps de requête ni secret. Les traces peuvent contenir les noms de spans et le statut HTTP, pas le payload.

Les dashboards et alertes ne doivent pas ajouter de tag de tenant. Une analyse par organisation relève des logs d’audit, avec leur contrôle d’accès.

## Menaces résiduelles

- Un jeton de scrape volé permet de lire les métriques globales jusqu’à rotation.
- Un accès à Grafana permet de voir le trafic et les latences, mais pas les payloads.
- Jaeger All-in-One conserve les traces en mémoire et sans authentification : il reste réservé au développement.
- Prometheus ne chiffre pas ses données au repos. Utiliser un disque chiffré et une politique de rétention en production.

Voir aussi le [modèle de menaces](threat-model.md).
