# Organisations

Une organisation regroupe des projets et des membres. Son slug est unique et stable. Le statut ACTIVE autorise les opérations métier. SUSPENDED les bloque. La suspension relève des opérations internes.

Le créateur devient OWNER dans la transaction de création. Les projets ciblent une organisation explicite via [l’API des organisations](../api/organizations-api.md). L’ancien POST projet cible l’espace personnel déterministe de l’utilisateur. Le GET historique liste les projets visibles via ses memberships.
