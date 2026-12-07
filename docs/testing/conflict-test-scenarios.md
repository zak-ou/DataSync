# Vérification des conflits

- Vérifier la priorité du serveur, l'application client, l'ordre d'acceptation et la fusion.
- Vérifier les valeurs nulles et absentes, l'imbrication, les tableaux et les chemins JSON Pointer.
- Relire les versions historiques, puis résoudre, abandonner ou tester une version attendue devenue obsolète.
- Renvoyer le Push et la résolution manuelle. Vérifier l'empreinte, l'identifiant de conflit et l'absence de mutations répétées.
- Mettre deux décisions manuelles en concurrence. Vérifier le résultat unique et le snapshot Pull.
- Forcer un rejet d'insertion ChangeLog après une résolution automatique. Vérifier le rollback de la version, du compteur et de la réservation.
- Vérifier l'isolation des snapshots et la protection des tombstones.
