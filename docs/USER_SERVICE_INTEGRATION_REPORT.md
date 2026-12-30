# Intégration locale du User Service · 7 décembre 2026

**Résultat.** La Gateway a renvoyé **201 DRAFT** pour la collecte **17** de l’organisateur **1**, après lecture de son profil MySQL par OpenFeign. Blood a créé la campagne **38**, avec `sourceEventId=17`. L’UUID **20c1f867-e180-4985-87f2-50ed13b4832b** relie l’outbox, le broker, le consommateur et la queue du professeur. Les commandes Postman, PowerShell et SQL figurent dans le [guide de démonstration](DEMO_SYNCHRONE_ASYNCHRONE.md).

## Provenance et périmètre

Après `git fetch origin`, `origin/main` pointe sur `ec64465` et contient le commit User `6bace26`. `git rev-list --left-right --count origin/main...origin/feature/user-service` a donné **7 / 0**. Les deux inventaires de `user-service/` ont exactement le même arbre Git `4c4be3e5d2133b5d1cb339a152dfe1bdc1977de5`. Le nouveau worktree d’analyse utilise `origin/main` en HEAD détachée.

La nouvelle branche locale part de `b41caaa`, qui contient Event `7535a64` et Blood `0de1d57`. Seul le module User a été repris de main. La configuration externe du collègue a servi de base à une configuration locale servie par le Config Server natif commun. Le Eureka, le Config Server et la Gateway déjà intégrés ont été conservés. Aucun commit de finalisation, push, merge dans main ni PR.

## Service récupéré et contrat

Java 17, Maven Wrapper, Spring Boot 4.2.0, Spring Cloud 2026.0.0, Web MVC, Data JPA, Validation, Connector/J, Lombok, Eureka Client, Config Client et springdoc 3.2.1. Les packages `entity`, `dto`, `repository`, `service` et `controller` couvrent quatre agrégats de données : `UserProfile` et les profils patient, médecin et bénévole associés en un-à-un. Chaque profil a son repository, son service, son contrôleur et ses DTO de requête/réponse. `exception` traite les erreurs REST et `config` configure OpenAPI. La spécification servie sur 8081 contient 25 opérations.

Le collègue configure MySQL sur 3306, la base `medilink_users` et Hibernate `ddl-auto=update`. Le module livré ne contient ni migration versionnée, ni Dockerfile, ni peuplement initial. Le profil local utilise **MySQL 8 sur 127.0.0.1:3307**, une base `medilink_users_demo`, un utilisateur SQL dédié, un projet Compose et un volume distincts. L’unique test d’origine charge le contexte Spring ; il utilise maintenant H2 en mémoire pendant Maven. Les vérifications HTTP ci-dessous utilisent MySQL.

| Question métier | Contrat observé |
|---|---|
| Créer un profil | `POST /api/users` valide les champs et renvoie **200** avec un `id` Long généré par MySQL. |
| Retrouver un utilisateur | `GET /api/users/{id}` renvoie **200** et le profil ou **404**. La lecture fournit également le test d’existence. |
| Vérifier son statut | Le profil contient `status` parmi `ACTIVE`, `INACTIVE` et `SUSPENDED`. |
| Lire le rôle | Le champ `role` vaut `PATIENT`, `DOCTOR`, `VOLUNTEER` ou `ADMIN`. Les validations Event existantes portent sur le statut. |
| Sécurité de l’API livrée | `keycloakId` est une référence métier unique. Le module ne configure pas de filtre d’authentification Spring Security. La démo écoute sur loopback. |

Le mock renvoyait `{"id":1001,"active":true}`. Le vrai GET retourne `id`, `keycloakId`, `firstName`, `lastName`, `email`, `phone`, `city`, `role` et `status`. Le client `UserClient` garde `@FeignClient(name="user-service")` et la même route. `UserSummary` décode uniquement l’ID et l’énumération de statut. `UserDirectory` vérifie que l’ID reçu correspond à la demande et accepte uniquement ACTIVE. Aucune migration PostgreSQL ni conversion d’identifiant. Les anciennes références fictives (dont 1001) restent des données historiques ; aucun rattachement à des profils personnels.

`HealthEventService.create`, `EventRegistrationService` et `VolunteerApplicationService` valident le profil avant l’écriture. Les autres opérations conservent leur comportement. Délais Feign de connexion et lecture : 1 s et 2 s. `UserDirectoryException` transmet les erreurs métier. Le profil local `user-demo` active DEBUG sur l’interface et FULL pour ce client. Le logger écrit la réponse JSON intégrale pour le gabarit fictif strict du Runner ; les autres profils sont limités à la projection ID/statut. Les données des en-têtes HTTP et les corps d’erreur sont exclus. Une corrélation générée côté Feign relie le client et le filtre HTTP User.

## Architecture et vérifications réseau

~~~mermaid
flowchart LR
    Client --> G["Gateway 9000"]
    G --> E["Event 8087"]
    G --> U["User 8081"]
    G --> B["Blood 8085"]
    E -->|OpenFeign| U
    U --> M["MySQL 3307"]
    E --> P["PostgreSQL 5433 et outbox"]
    E -->|Relais outbox| R["RabbitMQ 5672 / Management 15672"]
    R -->|Queue Blood| B
    R --> Q["Queue professor.demo"]
    B --> H["H2 sur fichier et inbox"]
    D["Eureka 8761"] -. découverte .-> G
    D -. découverte .-> E
    C["Config Server 8888"] -. configuration .-> U
    C -. configuration .-> G
    C -. configuration .-> B
~~~

Le mock Python de ce worktree, PID 3316 au moment de l’audit, a été arrêté et son inscription annulée. Eureka expose une seule instance UP de USER-SERVICE sur 8081. Le lanceur contrôle les inscriptions et attend la disponibilité des routes User et Event. Les accès direct et Gateway ont renvoyé le même profil pour l’ID 1.

La route `lb://user-service` sert `/api/users/**`, `/api/patients/**`, `/api/doctors/**` et `/api/volunteers/**`. Les chemins Event, Blood, Forum et dossier médical gardent leurs destinations. Preflight Angular sur 4200 : **200** ; origine externe : **403**. Actuator health sur Gateway, Config et Eureka : **200**. Via Gateway, Actuator env, la console H2 et le préfixe générique du service ont donné **404**. Les trois collections de profils spécialisés et la collection dons ont donné **200**. La Gateway garde les timeouts 2 s/5 s. Le port par défaut du Forum est **8084** sur sa branche. Forum et le service de dossier médical n’ont pas participé aux tests.

## Preuves métier et tests négatifs

| Essai | Résultat mesuré |
|---|---|
| Organisateur actif 1 | HTTP 200 de User en 10 ms lors de la création ; HTTP 201 de Event, relecture du brouillon identique. |
| Participant actif 2, candidat actif 3 | Inscription **7** sur l’événement **17**, mission **5**, candidature **7**. Chaque POST a renvoyé 201. |
| Profil absent 9007199254740991 | 404 User, puis **404 USER_NOT_FOUND**. PostgreSQL : 14 événements avant et après. |
| Profil 4 INACTIVE, profil 5 SUSPENDED | HTTP 200 de User, puis **409 USER_INACTIVE** dans les deux cas ; 14 événements avant et après. |
| Organisateur JSON `"abc"` ; chemin User `/api/users/abc` | **400 INVALID_BODY** pour le POST, nombre d’événements inchangé. **400** pour le GET. Le conseil d’exception User traite explicitement l’erreur de conversion. |
| Lecture MySQL retardée | Verrou temporaire de 9 s sur `user_profiles` dans la base isolée. Event a répondu **504 USER_SERVICE_TIMEOUT** ; 15 événements avant et après. |
| Processus Java User arrêté | **503 USER_SERVICE_UNAVAILABLE** ; 15 événements avant et après. Une relance via le lanceur puis un POST avec le même utilisateur ont créé le brouillon **18**. |
| Réponses non conformes, tests HTTP isolés | JSON tronqué, statut manquant/inconnu, ID discordant et HTTP 403 amont donnent **502**. HTTP 503 amont donne **503**. Les assertions contrôlent également le nombre d’écritures. |

### Extraits des journaux locaux


~~~text
2026-12-07T22:27:33.169+01:00 DEBUG 25076 --- [event-volunteer-service] [http-nio-127.0.0.1-8087-exec-7] c.m.eventvolunteer.client.UserClient     : ---> GET http://user-service/api/users/1 correlation=[2eb22c58-8bcd-4077-9757-77d48d4c86d2]
2026-12-07T22:27:33.179+01:00 DEBUG 25076 --- [event-volunteer-service] [http-nio-127.0.0.1-8087-exec-7] c.m.eventvolunteer.client.UserClient     : <--- HTTP 200 (10 ms) correlation=[2eb22c58-8bcd-4077-9757-77d48d4c86d2]
2026-12-07T22:27:33.180+01:00 DEBUG 25076 --- [event-volunteer-service] [http-nio-127.0.0.1-8087-exec-7] c.m.eventvolunteer.client.UserClient     : <--- JSON {"id":1,"keycloakId":"ml-demo-b3b0e1ef-3c57-4a43-94c5-92729e8b2168","firstName":"Demo","lastName":"MediLink","email":"ml-demo-b3b0e1ef-3c57-4a43-94c5-92729e8b2168@example.invalid","phone":null,"city":"Tunis","role":"VOLUNTEER","status":"ACTIVE"}
2026-12-07T22:27:33.179+01:00  INFO 7804 --- [user-service] [http-nio-127.0.0.1-8081-exec-6] c.m.userservice.config.DemoLookupLog     : GET /api/users/1 HTTP 200 correlation=2eb22c58-8bcd-4077-9757-77d48d4c86d2
2026-12-07T22:27:33.946+01:00  INFO 25076 --- [event-volunteer-service] [scheduling-1] c.m.e.messaging.producer.OutboxRelay     : RabbitMQ publication confirmée 20c1f867-e180-4985-87f2-50ed13b4832b medilink.event-volunteer.health-event.published.v1
2026-12-07T22:27:34.184+01:00  INFO 5868 --- [blood-donation-service] [org.springframework.amqp.rabbit.RabbitListenerEndpointContainer#0-1] t.e.d.m.consumer.HealthEventConsumer     : Imported message 20c1f867-e180-4985-87f2-50ed13b4832b healthEventId=17 campaignId=38
~~~

## Livraison RabbitMQ

L’outbox de la source 17 contient le payload v1, zéro échec et un published_at renseigné. Le GET de la campagne 38 confirme le type DON_DE_SANG, le statut PLANIFIEE et la source 17. Le contrat, les bindings Blood, la transaction inbox, le retry et la DLQ sont ceux de la base b41caaa.

| Étape | Ready professeur | ACK cumulés queue Blood | Ready DLQ Blood |
|---|---:|---:|---:|
| Avant le parcours | 1 | 2 | 3 |
| Après publication de la source 17 | 2 | 3 | 3 |
| Après les trois suites Newman | 6 | 7 | 3 |

À chaque relevé, la queue Blood avait un consommateur, zéro message ready et zéro unacked. L’exchange topic medilink.events lie la queue Blood et medilink.professor.demo à medilink.event-volunteer.health-event.published.v1. La lecture avec remise en file a vérifié l’ancien UUID d1570c33-72ca-402a-ba04-360da11c8beb et les cinq nouvelles publications.

| Source | UUID de publication | Campagne |
|---:|---|---|
| 17 | 20c1f867-e180-4985-87f2-50ed13b4832b | 38 |
| 19 | 1fc4b97d-56ea-465a-b403-38b7b6e10df3 | Aucune, AWARENESS |
| 21 | 6ddaf271-fdf0-4cb3-8980-fc30c5c1e9d1 | Aucune, AWARENESS |
| 22 | ff47560e-5e95-491e-a6bc-dd54e1557e36 | 39 |
| 23 | 28dae130-2757-427f-8c77-eda1744f507e | 40 |

## Non-régression

| Module ou parcours | Exécution | Résultat |
|---|---|---|
| Event & Volunteer | Wrapper Maven clean test puis clean package | 13/13 à chaque passage |
| Blood Donation | Wrapper Maven clean test puis clean package | 9/9 à chaque passage |
| User, Config, Eureka, Gateway | Wrapper de chaque module, clean package | 1/1 dans chaque module |
| Collection Event historique adaptée | 58 requêtes via Gateway, dont 6 préparations de profils | 81/81 assertions |
| Nouvelle collection User → Event → Blood | 7 requêtes | 9/9 assertions |
| Collection Event → Blood adaptée | 5 requêtes dont deux lectures de campagnes | 6/6 assertions |

Aucun test Maven ignoré. Les tests Event et Blood utilisent des conteneurs dédiés. Blood et Eureka tournaient déjà. Leurs builds ont été exécutés sur des copies temporaires de leurs sources pour garder leurs JAR et journaux ouverts. Le nombre de lectures de campagnes dans Newman dépend du délai de livraison. Une collision de nom de variable dans le logger a été corrigée avant de réexécuter les builds Event. Le premier lancement pendant la compilation ne disposait pas encore du JAR Event. Le lanceur complet a ensuite démarré et a été revérifié avec tous les services disponibles.

Pour rejouer les suites historiques depuis la racine :

~~~powershell
npx.cmd --yes newman@6.2.3 run event-volunteer-service/docs/postman/MediLink.postman_collection.json -e event-volunteer-service/docs/postman/MediLink.local.postman_environment.json
npx.cmd --yes newman@6.2.3 run docs/Event-Blood.postman_collection.json -e docs/Event-User-Blood.local.postman_environment.json --delay-request 550
~~~

## Inventaire et état Git

Le module User contient les sources du collègue, ses wrappers et son README. Les adaptations locales y ajoutent le filtre DemoLookupLog, le traitement du paramètre mal formé, H2 de portée test et la configuration de test. Les autres ajouts portent sur le Config Server, le Compose MySQL, le profil Feign, la collection de présentation, son environnement et les deux documents.

| Worktree | Référence | État et diff --stat |
|---|---|---|
| MediLink | feature/event-volunteer · 7535a64 | Propre, un commit local en avance, diff vide |
| MediLink-blood-donation | integration/blood-donation-rabbitmq · 0de1d57 | Propre, diff vide |
| MediLink-integration | integration/medilink-event-blood-user-gateway · b41caaa | Modifications locales détaillées ci-dessous |
| MediLink-user-service | HEAD détachée · ec64465 | Propre, diff vide |
| Six worktrees Kilo | HEAD détachées · daa86e6 | Tous propres, diffs vides |

Sortie de git status --short --branch dans le worktree de démonstration :

~~~text
## integration/medilink-event-blood-user-gateway
 M README.md
 M api-gateway/src/main/resources/application.yml
 M docs/Event-Blood.postman_collection.json
 M docs/run-integration.py
 M event-volunteer-service/README.md
 M event-volunteer-service/docs/postman/MediLink.local.postman_environment.json
 M event-volunteer-service/docs/postman/MediLink.postman_collection.json
 M event-volunteer-service/src/main/java/com/medilink/eventvolunteer/client/UserClient.java
 M event-volunteer-service/src/main/java/com/medilink/eventvolunteer/client/UserDirectory.java
 M event-volunteer-service/src/main/java/com/medilink/eventvolunteer/client/UserSummary.java
 M event-volunteer-service/src/test/java/com/medilink/eventvolunteer/EventVolunteerServiceApplicationTests.java
 M start-demo.cmd
?? config-server/src/main/resources/config/user-service.properties
?? docker/user-demo.yml
?? docs/DEMO_SYNCHRONE_ASYNCHRONE.md
?? docs/Event-User-Blood.local.postman_environment.json
?? docs/Event-User-Blood.postman_collection.json
?? docs/USER_SERVICE_INTEGRATION_REPORT.md
?? event-volunteer-service/src/main/java/com/medilink/eventvolunteer/client/DemoFeignConfig.java
?? event-volunteer-service/src/main/resources/application-user-demo.properties
?? user-service/.gitattributes
?? user-service/.gitignore
?? user-service/.mvn/
?? user-service/README.md
?? user-service/mvnw
?? user-service/mvnw.cmd
?? user-service/pom.xml
?? user-service/src/
~~~

Sortie de git diff --stat pour les fichiers déjà suivis :

~~~text
 README.md                                          |  10 +-
 api-gateway/src/main/resources/application.yml     |   2 +-
 docs/Event-Blood.postman_collection.json           |  40 +++-
 docs/run-integration.py                            |  51 ++++-
 event-volunteer-service/README.md                  |  44 +---
 .../MediLink.local.postman_environment.json        |   8 +-
 .../docs/postman/MediLink.postman_collection.json  | 238 ++++++++++++++++++++-
 .../medilink/eventvolunteer/client/UserClient.java |   2 +-
 .../eventvolunteer/client/UserDirectory.java       |   4 +-
 .../eventvolunteer/client/UserSummary.java         |   4 +-
 .../EventVolunteerServiceApplicationTests.java     |  10 +-
 start-demo.cmd                                     |   4 +-
 12 files changed, 349 insertions(+), 68 deletions(-)
~~~
