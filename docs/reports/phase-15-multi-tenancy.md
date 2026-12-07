# Phase 15 · Multi-tenancy, RBAC et sécurité

## Implémentation

DataSync rattache ses projets à des organisations dans un schéma PostgreSQL partagé. Les services contrôlent l’organisation, la membership courante, l’état du tenant et la permission correspondant à l’action. Les rôles globaux restent indépendants des rôles d’organisation.

- **Organisation et membership** — OrganizationController, OrganizationService et InvitationService gèrent les organisations, les membres, les invitations et le transfert. Le verrou sur l’organisation sérialise les écritures de membership. PostgreSQL impose au plus un OWNER par index partiel et au moins un OWNER à la fin de la transaction.
- **Autorisation** — AuthorizationService, Permission et RolePermissionMapping centralisent les décisions. TenantContext est immuable. ProjectAccessService dérive le tenant du projet. Les services des appareils, collections, documents, Push, Pull et conflits vérifient leur permission avant de traiter les données. [Matrice](../security/permission-matrix.md).
- **Projets et migration** — V11 ajoute les organisations, memberships, invitations, clés API, credentials appareil et événements de sécurité. Elle rattache les projets historiques à l’espace personnel de leur propriétaire d’origine. Le contrat de création historique utilise cet espace personnel, tandis que les nouvelles routes font choisir l’organisation. owner_id reste une donnée historique. [Migration](../database/tenant-migration.md).
- **Identités applicatives** — CredentialAuthenticationProvider et ApplicationCredentialFilter authentifient les clés API et credentials appareil dans Spring Security. CredentialManagementService émet les secrets uniques et applique l’expiration et la révocation. Les clés combinent des scopes de synchronisation ou de provisioning. Les appareils ont accès au Push/Pull de leur projet sous leur propre identité. [Identités](../architecture/identity-model.md).
- **Synchronisation et conflits** — Les contrats Push/Pull gardent leur forme. Les contrôles de projet et d’appareil précèdent la réservation, le rejeu et la lecture du journal. Les stratégies automatiques restent dans le moteur Push. La consultation, la configuration et les décisions manuelles exigent des permissions de plateforme distinctes.
- **Audit** — SecurityAuditService journalise les réussites sensibles dans leur transaction métier et rend les événements consultables par organisation. Les refus d’accès et d’authentification sont journalisés sans credentials ni snapshots. [Audit](../security/audit-logging.md).

## Invitations et sécurité

Le service génère un jeton aléatoire dont seul le hash est conservé. Le jeton est retourné une seule fois en profil dev. La création, la consultation et la révocation sont accessibles aux membres autorisés. L’acceptation reste bloquée, y compris en dev, tant qu’aucune preuve de possession du courriel ne peut être vérifiée. La livraison en production et l’insertion de memberships via invitation sont à activer avec ce prérequis.

La limitation de débit est locale à l’instance. Un credential volé est réutilisable jusqu’à expiration ou révocation. La révocation s’applique aux nouvelles authentifications et un changement de membership est vérifié aux prochaines requêtes. Le journal Pull expose tous les changements du projet aux appareils autorisés. La protection contre les fuites et l’escalade repose sur les contrôles applicatifs et les contraintes de base. [Modèle de menaces](../security/threat-model.md) · [Évaluation RLS](../security/row-level-security-evaluation.md).

## Vérifications

| Vérification | Résultat |
|---|---|
| `mvnw.cmd -B -ntp clean compile` | Compilation réussie avec la cible Java 21 |
| `mvnw.cmd -B -ntp test` | Exécutions intermédiaires de diagnostic |
| `mvnw.cmd -B -ntp clean verify` | 159 tests exécutés et réussis, 0 échec, 0 erreur, 0 ignoré. JAR produit |
| PostgreSQL 17, Flyway V10 → V11 | Deux projets historiques avec un seul espace personnel. Appareil, collection, document, opération, conflit, entrée du ChangeLog et compteurs identiques après migration |
| Santé HTTP dans les tests | Actuator HTTP 200 avec statut UP |
| Exécution du JAR en profil dev, PostgreSQL 17 dédié et requêtes PowerShell HTTP | Actuator UP, Swagger 200, trois schémas OpenAPI, création d’organisation et de projet, provisioning via API Key, Push/Pull DEVICE, révocation HTTP 401 et accès à l’audit |

Les tests ont tourné sous Java 22 avec compilation en Java 21. Le premier lancement des tests d’intégration a rencontré un moteur Docker arrêté. Docker Desktop a été démarré et la suite relancée. Le test des PATCH concurrents a mis en évidence l’état déjà chargé du projet après prise du verrou JPA. Le service rafraîchit l’entité avant d’appliquer un PATCH. Le test de rejeu a été adapté pour vérifier explicitement le retrait de membership et la non-utilisation de owner_id comme autorité. Sous Windows, le processus de l’essai HTTP conservait le JAR ouvert. L’essai a été isolé sur une copie du JAR dans un dossier temporaire.

## Suites

La phase 16 pourra instrumenter les décisions d’autorisation, les échecs de credential, les refus du limiteur et les résultats d’audit sans étiquettes de haute cardinalité. La vérification d’adresse, la livraison d’invitations et les flux documentaires par utilisateur nécessitent des travaux dédiés.
