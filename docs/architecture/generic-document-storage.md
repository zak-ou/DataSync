# Stockage générique des documents

Un projet contient des collections dans la table collections. Chaque document futur référencera une collection par UUID et stockera son contenu dans la colonne JSONB de documents. PostgreSQL conserve les clés étrangères, les transactions et l’unicité, tandis que JSONB permet aux applications d’utiliser leurs propres structures.

```mermaid
flowchart LR
    SDK[Futur SDK] --> Authorized[Contexte du projet autorisé]
    Authorized --> Lookup[Résoudre le nom dans ce projet]
    Lookup --> Collections[(Table collections)]
    Collections --> Documents[(Table documents, contenu JSONB)]
```

Les noms sont des valeurs liées dans les requêtes. Enregistrer products ajoute une ligne à collections. Le futur SDK résoudra products dans le projet autorisé et réutilisera son UUID lorsque nécessaire.

Exemple conceptuel du futur SDK

```dart
final products = dataSync.collection("products");
await products.create({"name": "Clavier", "price": 350, "quantity": 20});
```
