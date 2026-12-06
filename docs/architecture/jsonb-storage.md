# Stockage JSONB

Le champ data est un JsonNode mappé sur PostgreSQL JSONB. L’API expose un objet générique. Les clés et valeurs imbriquées peuvent varier entre documents. Les champs version et deleted situés dans data restent des données métier. Jackson relit les décimales JSONB avec BigDecimal afin de préserver la précision stockée.

Le validateur accepte uniquement un objet à la racine, y compris un objet vide. Les objets imbriqués, tableaux, chaînes, booléens, nombres finis et valeurs nulles restent admis selon les capacités de JSONB. PostgreSQL conserve sa contrainte de type racine.

| Propriété | Défaut | Mesure |
|---|---|---|
| datasync.documents.max-bytes | 262144 | Octets UTF-8 produits par la sérialisation JSON compacte, échappements inclus |
| datasync.documents.max-depth | 32 | Niveaux d’objets et de tableaux. La racine compte pour 1 et les feuilles primitives ne comptent pas |

Configurer les seuils via `DATASYNC_DOCUMENTS_MAX_BYTES` et `DATASYNC_DOCUMENTS_MAX_DEPTH`. La profondeur configurable est comprise entre 1 et 128. Le flux de mesure de taille interrompt la sérialisation au dépassement. La future entrée HTTP Push devra aussi imposer une limite de corps avant désérialisation, des limites de parsing et un plafond de lot.

La taille de page maximale est de 50. Avec le plafond par défaut, cela représente jusqu’à 12,5 Mio de JSON métier pour les documents conformes aux limites actuelles, auxquels s’ajoute l’enveloppe HTTP. Les anciens enregistrements et les changements de configuration peuvent modifier ce volume.
