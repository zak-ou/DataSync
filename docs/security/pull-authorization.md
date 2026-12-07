# Autorisation Pull

Le GET passe par la chaîne JWT stateless et la politique deny-by-default. Le titulaire du JWT doit être propriétaire du projet, et l'appareil doit être attaché au même projet. Le rôle ADMIN n'accorde aucun accès transversal. Les identifiants sont vérifiés avant de lire le compteur et le journal. Utiliser des identités d'installation adaptées dans un futur SDK de production. Les logs ne contiennent que les métadonnées et durées.
