# API Push

Envoyer `POST /api/v1/projects/{projectId}/sync/push` en JSON avec un JWT de plateforme doté de SYNC_PUSH, une clé API du projet dotée de sync:push ou le credential de l’appareil déclaré.

```json
{
  "deviceId": "10000000-0000-4000-8000-000000000001",
  "operations": [
    {
      "operationId": "20000000-0000-4000-8000-000000000001",
      "collectionId": "30000000-0000-4000-8000-000000000001",
      "documentId": "40000000-0000-4000-8000-000000000001",
      "type": "CREATE",
      "data": {"stock": 8}
    }
  ]
}
```

| Type | baseVersion | data |
|---|---|---|
| CREATE | Absente ou null | Objet JSON |
| UPDATE | Entier de 0 à 9223372036854775807 | Objet JSON de remplacement |
| DELETE | Entier de 0 à 9223372036854775807 | Absente ou null |

Les trois UUID de l’opération sont obligatoires. Les types sont sensibles à la casse. Les propriétés inconnues de l’enveloppe donnent 400. Une entrée mal formée ou une propriété inconnue dans une opération donne un rejet individuel. Si l’UUID d’opération est illisible, la position permet d’associer le résultat. Des clés JSON dupliquées et plusieurs valeurs racines rendent la requête invalide.

HTTP 200 fournit totalOperations, appliedOperations, conflictOperations, rejectedOperations, failedOperations, replayedOperations et results. APPLIED contient resultVersion. Un conflit de version peut inclure currentVersion, enregistré lors du premier traitement. FAILED indique une erreur technique temporaire avec retryable=true. Les conflits et rejets demandent une décision du client.

Renvoyer le même operationId et le même contenu dans le projet, l’appareil et la collection d’origine restitue le résultat définitif enregistré avec replayed=true. Les propriétés d’objet réordonnées et les nombres équivalents conservent leur empreinte. replayedOperations est un sous-ensemble des compteurs métier. Un lot peut contenir deux occurrences identiques et la seconde restitue le résultat de la première lorsque celle-ci est définitive.

Une mutation effective valide dans la même transaction le document, son résultat Push et une entrée du journal. DELETE inscrit un tombstone sans contenu. Les replays et les UPDATE qui conservent le même contenu n'avancent pas le curseur. Un échec d'écriture du journal annule la mutation et permet de renvoyer le même UUID. [Journal des mutations](../features/changelog.md).

Un conflit documentaire autorisé peut ajouter `conflictId`, `baseVersion`, `serverVersion` et `resolution`. Les versions de base supérieures à la version serveur produisent `INVALID_BASE_VERSION`. Une base historique indisponible pour la fusion produit `BASE_SNAPSHOT_UNAVAILABLE`. [API des conflits](conflicts-api.md).

| Code | Signification |
|---|---|
| INVALID_OPERATION | Champs, UUID ou type invalides |
| INVALID_BASE_VERSION | Version incompatible avec le type |
| INVALID_PAYLOAD | Données incompatibles avec le type ou les limites JSON |
| COLLECTION_NOT_FOUND | Collection inaccessible |
| DOCUMENT_NOT_FOUND | Document absent du périmètre |
| DOCUMENT_ALREADY_EXISTS | UUID déjà réservé à un document |
| DOCUMENT_DELETED | Tombstone ciblé par une mutation |
| VERSION_MISMATCH | Version client obsolète |
| CONCURRENT_MODIFICATION | Verrouillage optimiste |
| IDEMPOTENCY_KEY_REUSED | UUID déjà réservé à un autre contenu ou périmètre |
| LEGACY_OPERATION_RESULT_UNAVAILABLE | UUID historique réservé, résultat exact indisponible |
| OPERATION_IN_PROGRESS | Réservation en attente ou ligne PENDING historique, réessayable |
| REPEATED_DOCUMENT | Document déjà ciblé par une nouvelle opération du lot |
| INTERNAL_ERROR | Échec technique local |

Les erreurs globales utilisent ProblemDetail. Les statuts sont 400 pour le JSON ou l’enveloppe, 401 pour l’identité, 403 pour une route refusée, 404 pour le projet ou l’appareil, 413 pour le corps, 500 pour une défaillance globale et 503 pour le stockage indisponible. Un 503 peut suivre des commits déjà effectués. Renvoyer les opérations dont le résultat est incertain avec leurs identifiants et contenus d’origine.

Swagger et les exemples HTTP montrent les variantes. [Push](requests/push-sync.http) et [idempotence](requests/idempotency.http).
