# Évaluation de PostgreSQL RLS

RLS peut filtrer les lignes et borner les écritures même lorsqu’une requête omet son prédicat. Une adoption complète demanderait un rôle applicatif sans BYPASSRLS, distinct du propriétaire des tables, et FORCE ROW LEVEL SECURITY lorsque requis. Séparer le rôle de Flyway du rôle applicatif évite de réutiliser les privilèges de migration en exploitation.

Avec un pool, utiliser un contexte local à chaque transaction, initialisé avant la première requête sécurisée. Vérifier le comportement en cas de réutilisation de connexion, savepoint, rollback et travail asynchrone. Tester les lectures par jointure, les écritures, le bootstrap et l’isolement à chaque changement de tenant.

La phase 15 utilise les services d’autorisation, les contraintes et les requêtes délimitées comme frontières actives.
