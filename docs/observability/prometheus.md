# Prometheus

Prometheus scrape le serveur toutes les 15 secondes et évalue les règles toutes les 15 secondes. Sa configuration est versionnée dans `infra/observability/prometheus/`.

## Fichiers

| Fichier | Rôle |
|---|---|
| `prometheus.yml` | Cibles, intervalle, Alertmanager et fichiers de règles |
| `rules/datasync-alerts.yml` | Neuf alertes de disponibilité, synchronisation et capacité |

La cible `datasync-server` utilise `host.docker.internal:8080` car le serveur Java tourne sur l’hôte, pas dans Compose. `extra_hosts: host.docker.internal:host-gateway` rend ce nom résolvable sous Linux.

## Jeton de scrape

Le service `observability-token` vérifie que `OBSERVABILITY_SCRAPE_TOKEN` est non vide, écrit le secret dans le volume `observability_secrets` puis s’arrête. Prometheus dépend de sa réussite et lit `/etc/prometheus/secrets/scrape-token` via `authorization.credentials_file`. Le serveur Java doit recevoir la même valeur dans son environnement.

Aucun secret n’est présent dans `prometheus.yml`. Si le jeton est absent, le service d’initialisation échoue et Prometheus ne démarre pas : le système échoue fermé.

## Démarrage

```sh
docker compose --profile observability up -d prometheus
docker compose ps
```

Vérifier la cible :

```sh
curl -s http://localhost:9090/api/v1/targets
```

La cible `datasync-server` doit être `up`. L’interface `http://localhost:9090/targets` affiche la dernière erreur de scrape, notamment un 401.

## Rétention et stockage

La rétention est contrôlée par `PROMETHEUS_RETENTION`, par défaut `15d`. Les données sont conservées dans le volume `prometheus_data`. Pour un environnement de production, prévoir un disque dédié, une sauvegarde ou un stockage distant.

## Validation

```sh
docker run --rm --entrypoint promtool \
  -v "$PWD/infra/observability/prometheus:/etc/prometheus" \
  -v "$PWD/target/promtool-secrets:/etc/prometheus/secrets" \
  prom/prometheus:v2.54.1 check config /etc/prometheus/prometheus.yml
```

Le contrôle des règles est inclus dans `check config`. Le résultat attendu est `SUCCESS`.

## Diagnostic

| Symptôme | Cause probable | Action |
|---|---|---|
| `up=0`, erreur 401 | Jeton différent entre le serveur et le fichier | Redémarrer `observability-token` puis le serveur avec la même variable |
| `up=0`, connexion refusée | Serveur non démarré ou mauvais port | Vérifier `SERVER_PORT` et que le serveur écoute sur `0.0.0.0` |
| Endpoint 404 | Prometheus non exposé | Vérifier la dépendance `micrometer-registry-prometheus` et l’exposition Actuator |
| Aucune alerte | Règles non chargées | Vérifier `rule_files` et l’onglet Alertes |
| Données anciennes après changement | Rétention ou cache Grafana | Recharger Prometheus et vérifier la plage de temps |
