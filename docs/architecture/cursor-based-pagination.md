# Pagination par curseur

Le Slice du repository lit `project_id = ? AND cursor > ? ORDER BY cursor` avec une ligne supplémentaire pour établir la suite. La lecture avance par blocs internes de 16 entrées et s'arrête à la limite du client ou au budget d'octets. Le résultat est toujours un préfixe du flux. Une page de taille exactement égale à la limite peut être la dernière.

```mermaid
flowchart LR
    A[GET après 0] --> B[1 à 100]
    B --> C[Appliquer puis stocker 100]
    C --> D[GET après 100]
    D --> E[101 à 130, hasMore false]
```

Le curseur suivant est celui du dernier événement retourné. Une page vide garde la position demandée. Le serveur ne saute pas aux valeurs du compteur. Un curseur inférieur ou égal au compteur reste valable même sans ligne exactement à cette position.
