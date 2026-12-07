# Runbook · Accumulation de conflits

**Alerte liée :** `DatasyncConflictBacklog`.

## Symptômes

- `datasync_conflicts_pending` supérieur à 50 pendant 10 minutes ;
- hausse des conflits détectés sans résolution correspondante ;
- clients qui signalent des versions concurrentes ou des résolutions répétées.

## Vérifications

```promql
datasync_conflicts_pending
```

```promql
sum by (strategy) (rate(datasync_conflicts_detected_total[5m]))
```

```promql
sum by (strategy, outcome) (rate(datasync_conflicts_resolved_total[5m]))
```

```promql
histogram_quantile(0.95, sum by (le, strategy) (rate(datasync_conflicts_resolution_duration_seconds_bucket[5m])))
```

1. Vérifier que la jauge est fraîche : le rafraîchissement se fait toutes les 30 secondes.
2. Comparer les détections et les résolutions sur la même fenêtre.
3. Vérifier les erreurs d’allocation de curseur ou de transaction de résolution.
4. Identifier si un appareil ou un client utilise une stratégie inadaptée.
5. Ne pas résoudre manuellement en masse sans comprendre les versions en présence.

## Actions

- Si les résolutions échouent, appliquer le [runbook taux d’erreur](high-error-rate.md).
- Si un client produit un conflit en boucle, suspendre son trafic ou corriger sa stratégie.
- Si la file est uniquement due à un volume légitime, planifier une revue manuelle et augmenter la capacité de traitement.
- Conserver les identifiants internes dans PostgreSQL pour l’analyse ; ne pas les ajouter aux métriques.

## Post-incident

Documenter la cause, le nombre de conflits et la stratégie de résolution. Vérifier que les conflits résolus ne réapparaissent pas après un redémarrage.
