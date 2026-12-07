# Runbook · Mémoire JVM élevée

**Alerte liée :** `DatasyncHighHeapUsage`.

## Symptômes

- heap utilisé supérieur à 90 % pendant 5 minutes ;
- pauses GC longues, débit qui baisse, `OutOfMemoryError` possible ;
- redémarrages ou lenteurs inexpliquées.

## Vérifications

```promql
sum(jvm_memory_used_bytes{area="heap"}) / clamp_min(sum(jvm_memory_max_bytes{area="heap"}), 1)
```

```promql
histogram_quantile(0.95, sum by (le) (rate(jvm_gc_pause_seconds_bucket[5m])))
```

1. Vérifier la taille du heap et les limites du conteneur.
2. Vérifier le nombre de métriques et de tags : une nouvelle valeur libre peut créer des séries infinies.
3. Vérifier le nombre de requêtes en cours et la taille des réponses Pull.
4. Rechercher un `OutOfMemoryError` et un dump éventuel dans les logs.
5. Vérifier que Jaeger n’accumule pas des traces en mémoire sur la même machine.

## Actions

- Retirer ou corriger une métrique à cardinalité non bornée.
- Réduire temporairement la taille des pages Pull ou la concurrence.
- Redémarrer le serveur uniquement après avoir conservé un dump si l’outil le permet.
- Augmenter le heap si le profil mémoire est légitime, avec un test de charge.

## Post-incident

Analyser les métriques de cardinalité, les fuites de collections et les caches. Ajouter une limite de taille et un test de charge mémoire.
