# Vérification du Pull

Tester le projet vide, les pages initiales et incrémentales, la dernière page exacte, la reprise après une page non appliquée, les snapshots, les tombstones, les erreurs de paramètres et l'isolation. Comparer les résultats de deux appareils autorisés et vérifier que le GET laisse lastSyncAt inchangé.

Avec PostgreSQL 17, bloquer le compteur pendant des Push en cours puis appeler Pull. Vérifier la visibilité après libération. Vérifier qu'un budget d'octets tronque uniquement le suffixe et que celui-ci reste accessible dans la page suivante.

En essai HTTP sur une copie de la base, relire le bootstrap et mesurer le nombre de résultats et la taille d'un lot initial et d'une page incrémentale. [Requêtes](../api/requests/pull.http).
