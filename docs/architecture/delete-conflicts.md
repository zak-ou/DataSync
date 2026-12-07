# Suppressions et collisions

| Situation | SERVER_WINS | CLIENT_WINS, LAST_WRITE_WINS, FIELD_LEVEL_MERGE et MANUAL |
|---|---|---|
| UPDATE sur tombstone | Garder le tombstone | Revue manuelle |
| DELETE sur version active plus récente | Garder le document | Revue manuelle |
| DELETE sur tombstone | DOCUMENT_DELETED sans écriture | DOCUMENT_DELETED sans écriture |
| CREATE sur UUID de la collection déjà occupé | Garder le document | Revue manuelle |
| CREATE sur UUID hors collection | Code de collision générique | Code de collision générique |

Manuellement, USE_SERVER garde aussi un tombstone. USE_CLIENT peut appliquer un DELETE avec la version actuellement attendue. USE_CLIENT pour CREATE_CREATE est interdit. USE_CUSTOM peut remplacer un document actif avec des données explicitement fournies. USE_CLIENT et USE_CUSTOM ne ressuscitent pas un tombstone.
