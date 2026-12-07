# Grafana

Grafana est provisionné automatiquement : aucune création manuelle de source de données ou de tableau de bord n’est nécessaire.

## Accès

- URL locale : `http://localhost:3000`
- utilisateur : `GRAFANA_ADMIN_USER`, par défaut `admin`
- mot de passe : `GRAFANA_ADMIN_PASSWORD`

Le port est publié sur `127.0.0.1` uniquement. L’inscription publique est désactivée. Utiliser un mot de passe aléatoire dans le fichier local, jamais une valeur versionnée.

## Provisionnement

```text
infra/observability/grafana/
├── provisioning/
│   ├── datasources/prometheus.yml   → source « DataSync Prometheus » (uid datasync-prometheus)
│   └── dashboards/dashboards.yml    → dossier DataSync, actualisation 30 s
└── dashboards/
    ├── datasync-overview.json
    ├── datasync-synchronization.json
    ├── datasync-api-performance.json
    ├── datasync-conflicts.json
    ├── datasync-runtime.json
    └── datasync-security.json
```

Les fichiers sont montés en lecture seule. `allowUiUpdates: false` et `disableDeletion: true` empêchent une modification accidentelle depuis l’interface. Pour changer un tableau de bord, modifier le JSON puis redémarrer Grafana.

## Tableaux de bord

| Tableau de bord | Contenu |
|---|---|
| DataSync — Overview | Disponibilité, trafic, Push/Pull, latence et conflits |
| DataSync — Synchronization | Résultats Push, rejeux, tailles de lots, journal et curseurs |
| DataSync — API Performance | Débit par route, 5xx, p95, endpoints lents |
| DataSync — Conflicts | Jauge, détections, résolutions et rejets |
| DataSync — Runtime | HikariCP, heap, GC et CPU |
| DataSync — Security | Authentifications, refus, limiteur et révocations |

Toutes les requêtes agrègent les séries par des tags bornés. Une requête qui groupe par une valeur libre doit être refusée en revue.

## Vérification

1. Ouvrir **Connections → Data sources** : la source Prometheus doit être « default » et testable.
2. Ouvrir **Dashboards → DataSync** : six tableaux de bord doivent apparaître.
3. Sélectionner une plage de 6 heures avec du trafic récent.
4. Vérifier que les panneaux ne renvoient pas « No data ». Si Prometheus est `up` mais qu’un panneau est vide, la métrique ou le nom de tag a changé.

## Persistance

Le volume `grafana_data` conserve la base interne et les éventuelles annotations. Le provisioning reste la source de vérité pour les tableaux de bord versionnés. Supprimer le volume réinitialise Grafana mais pas Prometheus.
