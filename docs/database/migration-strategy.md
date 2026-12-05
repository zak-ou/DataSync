# Migrations PostgreSQL

Au démarrage, Flyway valide les sommes de contrôle puis applique les fichiers versionnés de `classpath:db/migration` dans l’ordre numérique. Hibernate démarre ensuite avec `ddl-auto: validate`. Les horodatages TIMESTAMPTZ stockent des instants absolus. Le fuseau de la session règle leur affichage. Les callbacks Java fournissent les dates d’audit.

Chaque fichier suit la convention `V<n>__<action_en_snake_case>.sql`. Les noms de contraintes commencent par pk_, fk_, uk_ ou ck_ et les index explicites par idx_. Les sept migrations initiales créent les tables dans l’ordre des dépendances. Les clés étrangères utilisent le comportement NO ACTION.

Pour faire évoluer un environnement partagé, ajouter le prochain numéro libre, vérifier les données déjà présentes et tester la migration sur une copie représentative ainsi que sur une base vide. Pour une nouvelle contrainte sur une table peuplée, prévoir la mise en conformité des lignes avant son activation. Préparer une sauvegarde et vérifier sa restauration avant le déploiement.

`flyway_schema_history` consigne le rang, la version, le script, sa somme de contrôle et le succès de l’installation. Une divergence de checksum exige de retrouver le fichier effectivement livré. Corriger le schéma par une nouvelle migration et conserver l’historique appliqué. Le nettoyage est désactivé et le baseline automatique est désactivé.

Les emails utilisent une représentation canonique en minuscules sans espaces périphériques. La contrainte unique porte sur cette valeur. Le futur service normalisera la saisie avant insertion. Les valeurs d’enum restent du texte borné par CHECK. Les champs JSONB présents doivent être des objets. Aucun compte n’est préinstallé.
