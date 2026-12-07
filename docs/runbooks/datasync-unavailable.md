# Runbook · DataSync indisponible

**Alerte liée :** `DatasyncServerDown`, `DatasyncApiUnavailable`.

## Symptômes

- Prometheus retourne `up{job="datasync-server"} = 0` ;
- `/actuator/health` échoue, retourne 503 ou ne répond pas ;
- les clients Push/Pull reçoivent des timeouts ou des erreurs de connexion.

## Impact

Les synchronisations sont retardées. Les clients doivent conserver leurs opérations locales et réessayer avec idempotence ; aucune donnée ne doit être supprimée côté client pendant l’incident.

## Vérifications immédiates

1. `docker compose ps` : PostgreSQL et le serveur sont-ils démarrés ?
2. `docker compose logs --tail=200 postgres` : erreurs de démarrage, disque plein, mot de passe.
3. `GET /actuator/health/readiness` : dépendance `db` ou `diskSpace` en échec ?
4. Dans Prometheus, ouvrir **Status → Targets** et lire l’erreur de scrape.
5. Vérifier que `OBSERVABILITY_SCRAPE_TOKEN` est identique côté serveur et fichier Prometheus.
6. Vérifier le port avec `SERVER_PORT` et que le serveur écoute sur l’interface attendue.

## Diagnostic

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
docker compose logs --tail=300 postgres
docker compose logs --tail=300 prometheus
```

Une erreur 401 sur le scrape signifie que le serveur est vivant mais que le jeton est incorrect. Une connexion refusée signifie que le processus n’écoute pas. Un health 503 oriente vers PostgreSQL ou le disque.

Si les logs applicatifs ne sont plus produits, vérifier la mémoire, le disque et un éventuel `OutOfMemoryError`. Un redémarrage ne doit être envisagé qu’après avoir conservé les logs et identifié la cause.

## Rétablissement

1. Si PostgreSQL est arrêté, le redémarrer et attendre `healthy`.
2. Si le disque est plein, libérer de l’espace ou augmenter le volume, puis redémarrer PostgreSQL si nécessaire.
3. Si le jeton a changé, mettre à jour l’environnement local, redémarrer le serveur puis recréer le secret Prometheus avec `docker compose --profile observability up -d --force-recreate observability-token prometheus`.
4. Vérifier `/actuator/health` puis un Push et un Pull de test.

## Post-incident

Documenter la durée, le nombre de synchronisations retardées, la cause et les données éventuellement perdues. Ajouter une alerte ou un test si le mode de panne n’était pas couvert.
