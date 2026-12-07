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
    json:
      add:
        service: datasync-server
      context:
        include: true
        prefix: ""
```

La sortie est un objet JSON par ligne, adapté à un collecteur Loki, Elasticsearch, OpenSearch ou un pilote cloud. Les champs fixes sont `@timestamp`, `@version`, `message`, `logger_name`, `thread_name`, `level`, `level_value` et `service`. Le nom `logstash` désigne le format Logstash, et non l’encodeur `logstash-logback-encoder` de la communauté.

L’encodeur intégré écrit les valeurs du MDC dans le message au lieu de créer des champs distincts. Une ligne de Push ressemble donc à :

```text
... "message":"[requestId=prod-json-check-0001] [traceId=9154...] [spanId=2f1b...] event=sync.push.completed operations=1 applied=1 conflicts=0 rejected=0 failed=0 replayed=0 elapsedMs=470"
```

Le pattern console de `application.yml` réutilise les mêmes clés `requestId`, `traceId` et `spanId`, ce qui permet à un collecteur d’extraire la corrélation par expression régulière ou en parsant le message. `logging.structured.gelf.add` n’existe pas : un ajustement de champ passe par `logging.structured.json.add`.

Pour vérifier le profil prod en local, se souvenir que `requiresChannel(...requiresSecure())` impose HTTPS : un certificat de développement et `SERVER_SSL_ENABLED=true` sont nécessaires, sinon chaque appel API répond par une redirection.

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
