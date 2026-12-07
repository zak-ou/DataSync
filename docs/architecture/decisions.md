# Décisions du modèle de données

## ADR-001 · PostgreSQL JSONB

**Contexte.** Les applications clientes décrivent leurs propres données.
**Décision.** Utiliser Jackson `JsonNode` et le type JSON Hibernate pour les trois colonnes PostgreSQL JSONB du document, de l’opération et du journal.
**Alternative.** Une table par type métier imposerait des migrations propres à chaque application. Du texte libre ferait perdre la validation syntaxique et les opérateurs JSON de PostgreSQL.
**Conséquence.** Le serveur peut stocker plusieurs structures dans une collection. Les futurs services définiront la validation applicative.

## ADR-002 · Identités UUID

**Contexte.** Un appareil doit pouvoir créer un document et référencer une opération pendant une coupure réseau.
**Décision.** Le client attribue un UUID global à chaque document et à chaque opération. Le serveur génère les UUID des cinq autres entités. Le champ documentId reste une référence logique dans les opérations et le journal.
**Alternative.** Un identifiant attribué après envoi demanderait une réconciliation des références locales.
**Conséquence.** CREATE peut précéder l’existence du document. La clé primaire de l’opération prépare la détection des répétitions. Une future couche de service devra vérifier le contenu d’une répétition et l’appartenance au projet.

## ADR-003 · Version optimiste

**Contexte.** Deux appareils peuvent modifier le même document depuis une même révision.
**Décision.** Hibernate gère le Long annoté `@Version`. Le client transmettra la version de référence pour UPDATE et DELETE. La version initiale persistée attendue est 0, à confirmer en test de persistance.
**Alternative.** Un verrou conservé pendant l’édition serait incompatible avec le travail hors ligne.
**Conséquence.** Le futur service devra comparer la version de référence et gérer un éventuel échec de verrouillage à l’écriture. Le test unitaire couvre uniquement l’état avant persistance.

## ADR-004 · Conservation des suppressions

**Contexte.** Un appareil déconnecté peut encore détenir un document supprimé ailleurs.
**Décision.** Le booléen deleted conserve la trace de suppression, ou tombstone. Le modèle permet de relire ces lignes sans filtre global.
**Alternative.** Une suppression physique immédiate perdrait l’état nécessaire à la propagation.
**Conséquence.** Les lectures métier devront exclure explicitement les tombstones. Toute purge future devra tenir compte des appareils en retard.

## ADR-005 · Journal des changements

**Contexte.** Une date updatedAt peut être partagée entre plusieurs mises à jour et représente uniquement la dernière modification.
**Décision.** ChangeLog est un événement immuable avec UUID technique, version résultante et snapshot. Un curseur situe cet événement dans le flux du projet.
**Alternative.** Un balayage des documents par horodatage ne conserve pas les états intermédiaires.
**Conséquence.** La future écriture du journal et du document devra être atomique. Le snapshot est copié en entrée et en lecture pour préserver sa valeur en mémoire. La conservation du journal aura un coût de stockage.

## ADR-006 · Isolation par projet

**Contexte.** Plusieurs projets peuvent utiliser les mêmes noms de collections et recevoir des UUID fournis par des clients.
**Décision.** Une collection et un appareil appartiennent chacun à un projet. Un document hérite du projet de sa collection. Une opération doit relier un appareil et une collection du même projet. Dans le journal, le projet doit correspondre à celui de la collection.
**Alternative.** Une simple vérification d’existence de chaque clé étrangère accepterait des liens entre projets.
**Conséquence.** V6 stocke le projet de l’appareil sur SyncOperation. Chaque association JPA écrit sa propre colonne. PostgreSQL contrôle les couples (device_id, project_id) et (collection_id, project_id), y compris lors des mises à jour. V7 applique le même contrôle à la collection du journal. Les services devront limiter les lectures et écritures au projet autorisé et vérifier la collection de chaque UUID reçu. L’identifiant d’appareil ne confère aucun droit. Les futures réponses HTTP utiliseront des représentations dédiées.

## ADR-007 · Curseur ordonné par projet

**Contexte.** Une séquence peut fournir 101 puis 102 à deux transactions qui valident dans l’ordre inverse. Un lecteur ayant mémorisé 102 risque de manquer 101.
**Décision.** Prévoir un compteur transactionnel par projet. Le futur écrivain verrouillera sa ligne, allouera le curseur et publiera le changement dans la même transaction que le document. Le verrou restera détenu jusqu’au commit ou au rollback. Une contrainte unique couvrira (project_id, cursor).
**Alternative.** Une séquence globale ou un tri par date de création ne garantissent pas l’ordre de publication.
**Conséquence.** Les publications d’un projet seront sérialisées, tandis que des projets distincts pourront progresser en parallèle. Le curseur suivra le flux entier du projet. La version optimiste suivra uniquement les révisions d’un document.

## ADR-008 · Authentification DataSync

BCrypt avec salt et coût 12 protège les empreintes des mots de passe. Spring Security vérifie les identifiants via DaoAuthenticationProvider. La limite UTF-8 préserve la sémantique du mot de passe.

Les jetons d’accès JWT signés permettent de vérifier chaque requête sans session partagée. OAuth2 Resource Server réalise la validation et la conversion des autorités avec les composants standards Spring Security. HS256 convient à ce monolithe qui émet et vérifie les jetons. Une architecture distribuée peut justifier une signature asymétrique et une rotation dédiée.

La plateforme authentifie actuellement ses développeurs. Les appareils et utilisateurs d’applications clientes auront des identités et des politiques distinctes. Les JWT DataSync contiennent une audience dédiée à la plateforme et des rôles de plateforme.

## ADR-009 · Collections génériques et noms stables

Une collection est une ligne PostgreSQL. Un modèle commun facilite l’intégrité relationnelle et l’atomicité entre les documents et leurs métadonnées. JSONB permet aux applications d’utiliser des structures différentes dans une même table.

Le couple projet et nom est unique. Le nom technique reste stable pour permettre au SDK de retrouver la collection dans le projet autorisé. L’UUID interne identifie la ressource pendant toute sa durée de vie.

Créer une table par collection multiplierait les opérations DDL, les objets à administrer et les chemins d’accès. Les noms restent des valeurs paramétrées. La validation des nouveaux noms se fait dans l’API et les données héritées conservent leurs noms.

## ADR-010 · Lectures et mutations de documents

Les deux routes publiques lisent les documents actifs dans le projet et la collection autorisés. Les mutations internes participent à une transaction appelante qui pourra aussi journaliser le résultat et les changements.

Le client fournit l’UUID et le serveur utilise une insertion stricte. La clé primaire globale interdit de recréer un document, y compris après suppression logique. Le contrôle explicite de baseVersion précède le verrouillage optimiste Hibernate. Le contenu métier utilise un objet JSONB avec des plafonds configurables et un remplacement complet.

## ADR-011 · Transactions indépendantes pour Push

Chaque opération validée réserve son UUID avant de muter le document. Sa réservation, sa mutation et sa finalisation utilisent une transaction unique. Le lot reste ordonné et permet des réussites partielles.

La clé primaire arbitre la concurrence de réservation. Le verrouillage optimiste arbitre les modifications documentaires. Un rejet ou conflit métier représentable est enregistré après rollback dans une transaction séparée. Les erreurs techniques gardent un résultat distinct.

Les deux plafonds indépendants bornent le corps et le nombre d’opérations. Les documents réutilisent leurs limites de taille et profondeur.

## ADR-012 · Rejeu des résultats Push avec empreinte persistée

L'UUID d'opération garde une portée globale. SHA-256 couvre le contexte et les champs métier à partir d'une représentation JSON canonique versionnée. La transaction qui valide la mutation conserve l'empreinte et le résultat dans PostgreSQL.

Le format de résultat utilise des colonnes explicites, notamment current_version pour les conflits de version. Les opérations antérieures à V8 conservent leur réservation et restent identifiables par l'absence d'empreinte. Une nouvelle lecture est autorisée dans le même périmètre et restitue seulement un résultat compatible avec l'empreinte stockée.

## ADR-013 · Journal transactionnel avec curseur par projet

V9 initialise un compteur par projet et ajoute un état de départ au journal à partir des documents existants. La transaction Push attribue le curseur par incrément de la ligne du projet après flush documentaire. Elle valide ensuite ensemble le snapshot ou tombstone, le résultat et la mutation. Le verrou de ligne maintient l'ordre de visibilité par curseur. Un rollback annule aussi l'incrément.

## ADR-014 · Pull par position dans un journal de projet

Pull vérifie le propriétaire et l'appareil, puis lit le compteur et un préfixe borné du journal dans une transaction REPEATABLE READ en lecture seule. La position reste côté client. Le GET ne met à jour ni le compteur ni l'appareil. Le client enregistre le dernier curseur effectivement appliqué avec les changements locaux.

## ADR-015 · Conflits versionnés par collection

MANUAL est la stratégie initiale. Le moteur lit les versions sous verrou et applique une décision dans la transaction de réservation et de journalisation. L'audit Push conserve les métadonnées initiales séparément de l'état courant du conflit. Une résolution manuelle a son propre identifiant unique et une empreinte canonique. Les tombstones restent protégés contre la résurrection.

## ADR-016 · Organisations dans un schéma PostgreSQL partagé

V11 associe les projets à une organisation. Une clé unique partielle et une contrainte différée garantissent la présence d’un seul OWNER à la validation. Le service sérialise les changements de membership et le transfert sur la ligne d’organisation. Le périmètre des ressources métier reste le projet.

## ADR-017 · Autorisation tenant et identités applicatives

Le JWT identifie une personne. Le serveur résout sa membership et sa permission à partir du projet ou de l’organisation ciblés. Les intégrations et appareils présentent des secrets révocables. Le projet et l’appareil authentifiés bornent Push et Pull. L’audit des réussites partage la transaction métier. La preuve de possession d’adresse est un prérequis pour activer l’acceptation des invitations.

## ADR-018 · Observabilité globale et secrets d’infrastructure

Les métriques Prometheus décrivent le serveur, pas un tenant. Le endpoint `/actuator/prometheus` utilise donc un jeton bearer d’infrastructure, distinct des JWT et credentials applicatifs. Un jeton absent ferme l’endpoint. Le filtre masque l’en-tête après validation pour que le filtre JWT aval ne tente pas d’interpréter ce secret.

Les mutations ne publient leurs compteurs qu’après le commit via `AfterCommit`. Un rollback ou un rejeu idempotent ne gonfle pas les compteurs de nouvelles opérations. Les erreurs d’observabilité sont absorbées : Prometheus, Grafana ou Jaeger ne peuvent jamais faire échouer une synchronisation.

Les tags sont limités à des énumérations, méthodes, statuts et templates de route. Les identifiants de tenant, projet, document, appareil, conflit ou utilisateur restent interdits. La jauge de conflits est rafraîchie par une tâche planifiée afin qu’un scrape ne déclenche pas de requête PostgreSQL.

Prometheus, Grafana, Alertmanager et Jaeger sont fournis par le profil Compose `observability`. Les ports sont liés à `127.0.0.1`, les dashboards sont provisionnés en lecture seule et le jeton circule par un volume partagé, jamais par un fichier versionné.
