# Autorisation Push

La route POST Push est ouverte explicitement aux utilisateurs authentifiés. Le JWT valide l’émetteur, l’audience et le sujet. Le projet doit appartenir à ce compte, y compris si le compte est ADMIN. L’appareil doit appartenir au projet du chemin. Ces contrôles s’exécutent avant la première mutation. Chaque opération résout sa collection puis son document dans ce même périmètre.

Les contraintes composites PostgreSQL renforcent le rattachement de la réservation. Une version actuelle est enregistrée après une relecture autorisée de la bonne collection et du bon document. Les replays redemandent l’accès au projet, à l’appareil et à la collection avant de lire les résultats. [Autorisation du rejeu](idempotency-authorization.md).

Les diagnostics techniques utilisent les identifiants, types, statuts et codes. Les diagnostics applicatifs omettent les données JSON et les jetons. Le pool JDBC désactive les détails PostgreSQL qui peuvent inclure des valeurs de colonnes. Voir [PGProperty](https://jdbc.postgresql.org/documentation/publicapi/org/postgresql/PGProperty.html). L’UUID d’appareil identifie une inscription. Avant l’ouverture à un SDK distribué, définir des credentials dédiés et la politique d’autorisation des installations.
