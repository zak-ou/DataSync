# Synchronisation initiale

Une installation neuve commence au curseur 0 et parcourt toutes les pages. Le journal contient le bootstrap V9 des documents antérieurs. Cette base historique donne l'état courant à la migration, avec des DELETE pour les documents déjà supprimés. Les versions et l'ordre du journal permettent l'application incrémentale. La politique actuelle conserve le journal. Une évolution de rétention devra fournir une reprise explicite.
