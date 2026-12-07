# Initialisation du journal en V9

Planifier une fenêtre de déploiement sans écrivain de l'ancienne version, l'arrêter, puis démarrer la version qui applique V9 avant de rétablir les écritures. La migration verrouille les tables du projet, des documents et du journal pendant la transaction d'initialisation. Un projet existant reprend au plus grand curseur déjà publié ou à zéro.

Chaque document actuel reçoit ensuite une entrée `bootstrap=true` dans l'ordre UUID de collection puis de document, par projet. Un document actif donne un CREATE avec son snapshot actuel, un document supprimé donne un DELETE sans snapshot. Les versions existantes sont conservées. Les entrées représentent l'état initial au moment de la migration. Les éventuelles entrées déjà présentes restent accessibles, puis le bootstrap publie l'état autoritatif courant après leur dernier curseur. Avant d'appliquer V9 à un historique partiel alimenté manuellement, rapprocher les entrées avec les documents et vérifier que les suppressions ont conservé leurs tombstones.

Flyway enregistre la migration dans la même exécution. Le redémarrage normal ne renouvelle pas les entrées de bootstrap. Le bootstrap ne réécrit pas les résultats idempotents historiques.
