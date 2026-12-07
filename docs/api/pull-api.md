# API Pull

`GET /api/v1/projects/{projectId}/sync/pull?deviceId={deviceId}&cursor=0&limit=100` accepte un JWT de plateforme doté de SYNC_PULL, une clé API du projet dotée de sync:pull ou le credential de l’appareil déclaré. La requête GET est sans corps. La réponse contient `Cache-Control: no-store`.

| Paramètre | Règle |
|---|---|
| deviceId | UUID obligatoire d'un appareil du projet |
| cursor | Entier Long non négatif, 0 par défaut |
| limit | Entier de 1 à 500, 100 par défaut |

HTTP 200 contient `projectId`, `cursor`, `nextCursor`, `hasMore`, `count` et `changes`. Chaque changement expose `cursor`, `collectionId`, `documentId`, `operationType`, `version`, `snapshot` et `createdAt`. DELETE a toujours `snapshot: null`. Une page vide conserve le curseur demandé, avec `hasMore: false`.

| HTTP | Situation |
|---|---|
| 400 | Paramètre mal formé ou `CURSOR_AHEAD_OF_SERVER` lorsque le curseur dépasse le compteur visible |
| 401 | Credential absent ou invalide |
| 404 | Projet ou appareil absent ou inaccessible |
| 500 | Erreur inattendue |
| 503 | Stockage temporairement indisponible ou délai de lecture dépassé |

Les octets JSON encodés des événements sont limités à environ 4 Mio par page, hors enveloppe. Si un seul événement dépasse le budget, il est renvoyé seul pour permettre la progression. Le contrat conserve les entiers JSON 64 bits. Les clients Web doivent préserver les valeurs au-delà de 2^53 − 1 en utilisant un lecteur JSON qui conserve les entiers exacts et un type ou une chaîne décimale pour les stocker. [Exemples HTTP](requests/pull.http).
