# Mots de passe

BCrypt utilise un salt et un coût initial de 12. L’inscription exige au moins 12 unités UTF-16 et accepte jusqu’à 72 octets UTF-8. Les entrées non encodables ou contenant NUL sont refusées sans troncature. Le mot de passe est conservé tel que saisi lors de la comparaison.

L’email est nettoyé puis normalisé en minuscules. La contrainte uk_user_email arbitre les inscriptions concurrentes. Les autres erreurs de persistance reçoivent une réponse interne générique. Les DTO de requête masquent leurs valeurs dans toString.
