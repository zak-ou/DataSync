# Autorisation du rejeu

Le JWT doit être valide et son titulaire doit posséder le projet. L'appareil doit être rattaché à ce projet. Toute entrée fait l'objet d'un contrôle de collection avant lecture du résultat, y compris après une collision. La lecture borne la ligne au projet et à l'appareil, puis vérifie la collection de l'opération enregistrée.

Pour une demande autorisée qui réutilise un UUID réservé hors de son périmètre, le serveur renvoie le code générique `IDEMPOTENCY_KEY_REUSED`. La réponse contient seulement l'UUID fourni et les champs d'état génériques. Un appareil hors du projet demandé donne le 404 ordinaire. Une collection inaccessible donne le rejet `COLLECTION_NOT_FOUND`.

L'UUID d'appareil représente une inscription. Il reste transmis sous le JWT du propriétaire pour cette version du Push. Les diagnostics applicatifs utilisent les UUID et les statuts ou codes techniques, sans inclure le JWT ni les valeurs du document.
