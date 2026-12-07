# Conservation du journal

Le journal est append-only dans le chemin métier. Il conserve les snapshots historiques et les tombstones. La rétention devra prendre en compte la durée hors ligne maximale, la confidentialité des données anciennes, la taille du stockage et le traitement des clients situés avant le premier curseur disponible.

Le futur lecteur devra définir la reprise complète après expiration d'un curseur. L'UUID de demande et son résultat idempotent ont une durée de vie distincte du journal. Durant cette phase, le journal et les compteurs restent en base sans suppression planifiée.
