# Modèle de menaces

| Risque | Protection |
|---|---|
| BOLA, IDOR, fuite inter-tenant | Tenant dérivé du projet, contrôle de membership, requêtes bornées et clés étrangères |
| BFLA, escalade | Permissions explicites, endpoints administratifs réservés au JWT, transitions de rôle sérialisées |
| Mass assignment | DTO par action et contrôle des champs du PATCH organisation |
| Vol et rejeu de credential | TLS sous profil prod, secret aléatoire, comparaisons de hash, durée finie, révocation |
| Rejeu d’invitation | Acceptation désactivée tant que la vérification d’adresse manque |
| Brute force | Limitation locale aux opérations sensibles, plafond configurable et 429 |
| Exposition des données | Métadonnées de clé publiques, secrets à l’émission, no-store et absence de snapshots dans l’audit |
| Fuite de contexte | SecurityContext stateless, valeur immuable et vérification du projet pour chaque service |

Le compteur est local au processus et à l’adresse de connexion. Un déploiement distribué nécessite une protection complémentaire à l’entrée, et un proxy doit établir sa politique d’adressage de confiance. La relecture des permissions protège les requêtes futures. Une opération déjà autorisée peut se terminer pendant une révocation concurrente.
