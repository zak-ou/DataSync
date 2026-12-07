# Runbook · Saturation du pool PostgreSQL

**Alerte liée :** `DatasyncDatabasePoolSaturation`.

## Symptômes

- `hikaricp_connections_active / max` supérieur à 85 % pendant 5 minutes ;
- `hikaricp_connections_pending` supérieur à zéro ;
- latence Push/Pull en hausse, timeouts d’acquisition de connexion.

## Vérifications

```promql
hikaricp_connections_active{pool="HikariPool-1"}
```

```promql
hikaricp_connections_pending{pool="HikariPool-1"}
```

```promql
histogram_quantile(0.95, sum by (le) (rate(hikaricp_connections_acquire_seconds_bucket{pool="HikariPool-1"}[5m])))
```

1. Identifier les transactions longues et les verrous dans PostgreSQL.
2. Vérifier qu’un endpoint lent ne retient pas une connexion pendant un calcul ou un appel externe.
3. Vérifier le nombre de threads Tomcat et la concurrence Push/Pull.
4. Vérifier que la base n’est pas en saturation CPU, I/O ou disque.
5. Comparer le pool configuré à la limite de connexions PostgreSQL.

## Actions

- Annuler une transaction bloquée après sauvegarde des informations de diagnostic.
- Réduire la concurrence d’un batch ou d’un endpoint fautif.
- Si PostgreSQL est sain et que les connexions sont toutes occupées par des requêtes légitimes, augmenter progressivement le pool et la limite PostgreSQL, jamais l’un sans l’autre.
- Ne pas redémarrer en boucle : un redémarrage peut aggraver la reconnexion et perdre les traces utiles.

## Post-incident

Revoir les requêtes lentes et les index. Ajouter une métrique de durée par endpoint si le diagnostic a été difficile. Documenter la nouvelle taille de pool et sa justification.
