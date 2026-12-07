# API des conflits

Toutes les routes utilisent un JWT de plateforme. La lecture exige CONFLICT_READ. La résolution et le rejet manuel exigent CONFLICT_RESOLVE. La modification de stratégie exige CONFLICT_CONFIGURE. Les réponses avec snapshots incluent Cache-Control no-store.

| Méthode et chemin sous /api/v1/projects/{projectId} | Fonction |
|---|---|
| PATCH /collections/{collectionId}/conflict-strategy | Corps {"strategy":"MANUAL"}, retourne la collection |
| GET /conflicts | Résumés sans snapshots, filtres status, collectionId, documentId, conflictType, strategy |
| GET /conflicts/{conflictId} | Versions et snapshots historiques |
| POST /conflicts/{conflictId}/resolve | Résolution versionnée et idempotente |
| POST /conflicts/{conflictId}/dismiss | Corps facultatif {"reason":"…"}, 240 caractères au plus |

La liste utilise page=0 et size=20 par défaut, maximum 100, ordre date puis UUID décroissants. La réponse Push ajoute conflictId, baseVersion si disponible, serverVersion et resolution. KEEP_SERVER conserve le statut CONFLICT et ne représente aucune mutation. Un replay Push garde les métadonnées de la première réponse, même après une décision manuelle.

Le corps de résolution contient resolutionId, decision, expectedServerVersion et resolvedData uniquement pour USE_CUSTOM. Utiliser USE_SERVER pour conserver l'état, USE_CLIENT pour appliquer la demande compatible ou USE_CUSTOM pour remplacer par un objet JSON. Un 409 RESOLUTION_STALE fournit la version actuelle et l'indicateur de suppression lorsque le document existe. Pour un document actif, consulter aussi le GET documentaire avant de renvoyer la résolution. Un 409 RESOLUTION_ID_REUSED signale un identifiant déjà utilisé. Un conflit terminal refuse les nouvelles décisions. Une répétition de dismiss garde son résultat initial.

Les requêtes invalides donnent 400, les ressources non autorisées donnent 404 et l'identité invalide donne 401. Les erreurs utilisent ProblemDetail. [Exemples HTTP](requests/conflicts.http).
