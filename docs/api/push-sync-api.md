# API Push

Envoyer `POST /api/v1/projects/{projectId}/sync/push` en JSON avec le Bearer JWT du propriétaire.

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

HTTP 200 fournit totalOperations, appliedOperations, conflictOperations, rejectedOperations, failedOperations et results. APPLIED contient resultVersion. Un conflit de version peut inclure currentVersion après relecture autorisée. FAILED contient INTERNAL_ERROR et retryable=true. Les conflits et rejets demandent une décision du client.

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
| DUPLICATE_OPERATION | UUID d’opération déjà utilisé |
| REPEATED_DOCUMENT | Document déjà ciblé par une entrée valide du lot |
| INTERNAL_ERROR | Échec technique local |

Les erreurs globales utilisent ProblemDetail. Les statuts sont 400 pour le JSON ou l’enveloppe, 401 pour l’identité, 403 pour une route refusée, 404 pour le projet ou l’appareil, 413 pour le corps, 500 pour une défaillance globale et 503 pour le stockage indisponible. Un 503 peut suivre des commits déjà effectués. Le doublon renvoie le code générique sans rejouer le résultat original.

Les exemples Swagger et le [fichier HTTP](requests/push-sync.http) montrent les variantes.
