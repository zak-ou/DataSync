# Actuator

Spring Boot Actuator expose trois endpoints HTTP utiles. Les détails internes des composants de santé restent masqués.

| Endpoint | Authentification | Réponse attendue |
|---|---|---|
| `GET /actuator/health` | publique | `{"status":"UP"}` |
| `GET /actuator/health/liveness` | publique | État du processus et de la boucle d’événements |
| `GET /actuator/health/readiness` | publique | `readinessState`, PostgreSQL et espace disque |
| `GET /actuator/info` | publique | Nom, description et version du build |
| `GET /actuator/prometheus` | jeton d’infrastructure | Métriques au format Prometheus |

## Santé

`management.endpoint.health.show-details=never` et `show-components=never` empêchent d’exposer les erreurs JDBC, les chemins de migration ou les secrets de configuration. Une sonde de liveness ne doit pas redémarrer un processus dont la base est temporairement indisponible ; la readiness porte les dépendances.

Les groupes sont activés par `management.endpoint.health.probes.enabled`. Kubernetes ou un load balancer peuvent utiliser `/actuator/health/readiness` avant d’envoyer du trafic et `/actuator/health/liveness` pour décider d’un redémarrage.

## Prometheus

`/actuator/prometheus` est protégé par `OBSERVABILITY_SCRAPE_TOKEN`, transmis avec `Authorization: Bearer <jeton>`. Un jeton vide ou absent ferme l’endpoint : aucun accès anonyme n’est possible. Les JWT de plateforme et les clés API de projet sont refusés.

Exemple local :

```powershell
$token = $env:OBSERVABILITY_SCRAPE_TOKEN
Invoke-RestMethod -Headers @{ Authorization = "Bearer $token" } http://localhost:8080/actuator/prometheus
```

Prometheus lit le même secret depuis un fichier partagé généré par le service Compose `observability-token`. Le jeton n’apparaît ni dans `compose.yaml`, ni dans un fichier versionné.

## Exposition et profils

- `health` et `info` restent accessibles sans authentification car ils ne contiennent aucun secret.
- L’index Actuator n’est pas exposé ; seuls les endpoints listés ci-dessus le sont.
- Le profil test désactive les exports externes et fournit un jeton de fixture.
- Le profil prod exige HTTPS et désactive Swagger ; Actuator reste sur le port applicatif.

## Diagnostic

| Symptôme | Vérification |
|---|---|
| `/actuator/health` répond 503 | Consulter les logs et la readiness ; PostgreSQL ou disque |
| `/actuator/prometheus` répond 401 | Vérifier le jeton, l’en-tête Bearer et l’absence d’espace |
| Prometheus indique `up=0` | Vérifier que le serveur écoute sur le port 8080 et que `host.docker.internal` résout |
| Endpoint absent | Vérifier `management.endpoints.web.exposure.include` et le registre Prometheus |
