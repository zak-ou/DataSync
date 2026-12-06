# Limites de sécurité

Les POST d’authentification limitent le corps à 16 Kio. Une exposition publique requiert HTTPS, des limites de débit et de concurrence pour limiter la force brute, le credential stuffing et la saturation BCrypt. Mesurer le coût sur l’infrastructure cible. Les erreurs de connexion sont génériques. La réponse 409 à l’inscription peut révéler qu’une adresse existe.

Un jeton intercepté peut être rejoué jusqu’à son expiration. Protéger les jetons côté client et la clé côté serveur. Une fuite de clé autorise la création de jetons. Prévoir une procédure de rotation et une stratégie de révocation avant un déploiement public. Le profil est relu sur /auth/me. Les futures routes devront prévoir la vérification des comptes désactivés et les changements de rôles.
