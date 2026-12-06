# Synchronisation Push

Un propriétaire authentifié peut envoyer un lot depuis un appareil enregistré dans son projet. Le serveur lit chaque opération dans l’ordre et retourne un résultat dans la même position. Les clients fournissent les UUID d’opération et de document. Les trois types acceptés sont CREATE, UPDATE et DELETE.

La validation de l’enveloppe précède les mutations. Une fois le lot accepté, une erreur locale produit un résultat individuel. Des opérations déjà validées restent persistées si une indisponibilité globale interrompt le lot.

Réserver cette première version aux environnements de développement contrôlés. Le rejeu complet des réponses et la publication du journal arrivent dans les phases suivantes.

Voir le [contrat HTTP](../api/push-sync-api.md) et les [limitations transactionnelles](../architecture/sync-transaction-strategy.md).
