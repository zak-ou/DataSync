# Autorisation Pull

Le GET passe par Spring Security stateless. Le titulaire d’un JWT doit disposer de SYNC_PULL dans l’organisation du projet. Une clé API exige le scope sync:pull et le même projet. Un credential DEVICE exige également la correspondance avec l’appareil déclaré. Le service vérifie les identifiants avant de lire le compteur et le journal complet du projet. Les logs contiennent les métadonnées et durées.
