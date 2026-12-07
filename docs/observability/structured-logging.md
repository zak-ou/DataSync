# Journalisation structurée

## Corrélation

Chaque requête HTTP reçoit un identifiant de corrélation :

- en-tête accepté : `X-Request-ID` ;
- format : 8 à 128 caractères, commençant par une lettre ou un chiffre, puis `A-Z a-z 0-9 . _ : -` ;
- une valeur absente, invalide ou fournie plusieurs fois est remplacée par un UUID généré ;
- l’identifiant est renvoyé dans la réponse et placé dans le MDC sous la clé `requestId` ;
- le MDC précédent est restauré à la fin de la requête.

Le filtre s’exécute à la plus haute priorité, avant Spring Security, afin que les refus d’authentification soient aussi corrélés.

## Profil dev

Le pattern console reste lisible :

```text
2026-12-07T14:00:00.000+01:00 INFO  [requestId=...] [traceId=...] [spanId=...] com.datasync... - message
```

Les logs `com.datasync` sont en `DEBUG`. Le niveau racine reste `INFO` pour éviter le bruit des bibliothèques.

## Profil prod

Spring Boot utilise l’encodeur Logstash :

```yaml
logging:
  structured:
    format:
      console: logstash
    logstash:
      add:
        service: datasync-server
      mdc:
        requestId: requestId
        traceId: traceId
        spanId: spanId
```

La sortie est un objet JSON par ligne, adapté à un collecteur Loki, Elasticsearch, OpenSearch ou un pilote cloud. Les champs incluent l’horodatage, le niveau, le logger, le message, `requestId`, `traceId`, `spanId` et le service.

Un `Start-Process` qui redirige la sortie vers un fichier capture un descripteur non interactif. Spring Boot y conserve alors son encodeur JSON mais sérialise les placeholders en dur, sans les valeurs du MDC. Pour consulter les journaux corrélés en développement, lancer l’application dans un terminal (console interactive) :
```sh
java -jar target/datasync-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

## Données interdites

Ne jamais journaliser :

- un mot de passe, un hash ou un JWT ;
- une clé API, un credential appareil ou le jeton de scrape ;
- un corps de requête contenant des données métier ;
- un jeton d’invitation en clair ;
- une adresse IP ou un courriel dans un message de métrique.

Les erreurs HTTP utilisent `server.error.include-message: never` et `include-stacktrace: never`. Les exceptions techniques sont corrélées par identifiant mais leur message brut n’est pas renvoyé au client.

## Bonnes pratiques

- journaliser des identifiants techniques (UUID de requête) et des résultats énumérés, pas des identifiants métier ;
- préférer `log.warn("... type={}", failure.getClass().getSimpleName())` à un message d’exception dynamique ;
- ne pas concaténer une valeur utilisateur dans le nom d’un compteur ou d’un logger ;
- conserver la corrélation lors d’un appel asynchrone en propageant le contexte Micrometer.
