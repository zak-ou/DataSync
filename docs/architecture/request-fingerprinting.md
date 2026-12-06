# Empreinte des opérations Push

La version 1 applique SHA-256 à un objet canonique encodé en UTF-8. Il contient `fingerprintVersion`, `projectId`, `deviceId`, `operationId`, `collectionId`, `documentId`, `type`, `baseVersion` et `data`. Les UUID utilisent leur représentation standard en minuscules. Les champs optionnels absents sont convertis en `null`. La position dans le lot et le JWT sont exclus.

Les clés d'objet sont triées récursivement selon l'ordre des unités UTF-16 de Java. Les tableaux conservent leur ordre. Les chaînes conservent leur texte, espaces et caractères Unicode inclus. Les nombres sont représentés par un coefficient exact sans zéros finaux et un exposant décimal si nécessaire. Ainsi 1, 1.0 et 1e0 ont les mêmes octets. Les valeurs `null` à l'intérieur des objets sont conservées et diffèrent d'une propriété absente. Le parseur rejette les clés dupliquées avant le calcul.

La base conserve 64 caractères hexadécimaux minuscules et la version de l'algorithme. Une nouvelle version devra conserver les règles nécessaires à la comparaison avec les empreintes antérieures.
