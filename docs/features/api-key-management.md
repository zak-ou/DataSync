# Clés API

Les clés appartiennent à un projet. Le propriétaire ou un administrateur de son organisation peut les créer, les lister et les révoquer. La divulgation unique se fait dans la réponse de création avec Cache-Control no-store.

Pour tourner une clé, créer sa remplaçante avec les scopes nécessaires, mettre à jour le backend de confiance, vérifier son accès puis révoquer l’ancienne. Le client distribué utilise un credential DEVICE dédié. [Contrat HTTP](../api/api-keys-api.md).
