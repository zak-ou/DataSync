# Validation du ChangeLog

- Vérifier les compteurs des nouveaux projets, les versions et snapshots CREATE/UPDATE/DELETE, y compris le tombstone.
- Renvoyer les UUID initiaux et vérifier le nombre d'entrées. Vérifier aussi un UPDATE identique, un conflit de version et un document absent.
- Forcer l'échec de l'insertion du journal puis de la finalisation de l'audit. Vérifier l'atomicité et réessayer les mêmes UUID.
- Bloquer l'allocation d'un projet dans une transaction PostgreSQL distincte. Vérifier l'attente de deux Push, l'invisibilité de la réservation, l'indépendance d'un autre projet et la réutilisation après rollback. Lire ensuite le journal avec un Slice d'une entrée.
- Démarrer sur une copie de la base V8. Vérifier les snapshots et tombstones de bootstrap et la reprise de l'allocation après redémarrage.
- Vérifier le plan d'une requête incrémentale bornée sur plusieurs milliers d'entrées de plusieurs projets.
