# Intégration Forum–User de MediLink

**8 décembre 2026 — branche `integration/medilink-with-forum`.** Les cinq services ont échangé sur un banc local isolé. Forum a accepté une publication d’un auteur ACTIVE, refusé quatre tentatives invalides ou impossibles, puis créé une discussion à partir d’un véritable message Event. La fusion reste ouverte.

## Reprise et décisions

HEAD et la base distante RDV pointaient sur `d8e3e27575a3fe54c9ccee0ac5ffbb3f64202bb8`. MERGE_HEAD était `0d56fc66ad6c849c8958238da0e6ed2620db449a`. L’index initial contenait l’import Forum (89 chemins, 5 570 insertions, dont le remplacement du fichier .gitkeep). Son sous-arbre Forum correspondait à MERGE_HEAD. Aucun chemin en conflit.

Six fichiers différaient de l’index initial, pour 174 ajouts et 21 suppressions selon Git. Ils correspondent aux travaux annoncés sur UserClient, UserSummary, ExternalServiceException, GlobalExceptionHandler, FeignUserValidationService et son test unitaire. Quatre fichiers étaient nouveaux sur disque : DemoFeignConfig, application-integration.yml, application-user-demo.yml et ForumUserIntegrationTest. Git permet cette attribution par comparaison, sans identifier l’auteur des écritures non commitées.

Le dernier rapport Surefire retrouvé indiquait un échec (503 attendu, 504 reçu). Le source récupéré utilisait déjà un serveur HTTP de test multithread. Les exécutions finales passent le scénario 503 et le scénario timeout 504. Le test libère désormais son exécuteur. La démo utilise le véritable User Service, découvert par Feign sous le nom `user-service`. La projection Forum ne lit que l’ID, le rôle et le statut. Une discordance d’ID, un champ obligatoire manquant ou une valeur d’énumération inconnue entraîne un refus. Les traces HTTP détaillées du client sont limitées au profil `user-demo`. La réponse complète de User et ses coordonnées sont exclues de cette journalisation.

## Architecture et ports

| Composant | Port de démonstration | Banc exécuté | Persistance ou liaison |
|---|---:|---:|---|
| Eureka | 8761 | 18761 | Registre commun |
| Config Server | 8888 | 18888 | Profil native, configuration Forum servie depuis classpath:/config |
| API Gateway | 9000 | 19000 | Routes Eureka, CORS pour Angular |
| User | 8081 | 18081 | MySQL 3307 en Compose, H2 mémoire en mode MySQL sur le banc |
| Event & Volunteer | 8087 | 18087 | PostgreSQL commun, base Event dédiée et outbox |
| Blood Donation | 8085 | 18085 | H2 fichier en démonstration, mémoire sur le banc |
| Forum | 8084 | 18084 | PostgreSQL commun, base Forum dédiée, inbox à clé primaire UUID |
| RDV & Consultation | 8090 | 18090 | Express/TypeScript, MySQL dédié 3308 en Compose, MariaDB 10.4 sur 23307 sur le banc |
| PostgreSQL | 5433 | 25432 | Version 17.12 sur le banc, deux bases distinctes |
| RabbitMQ | 5672 / 15672 | 15673 AMQP | Broker 4.2.0, observation par client AMQP |
| Angular | 4200 | 4200 | Build de production servi localement, relais de 9000 à la Gateway isolée |

Les ports 8761 et 8888 étaient déjà occupés. Le banc a utilisé des processus et des bases propres. Le chemin Gateway `/api/forum/**` existait. Les routes RDV ajoutées couvrent appointments, consultations et availabilities. Le frontend utilise la Gateway pour RDV et présente la première page de discussions sur `/forum`. La saisie des publications, les commentaires, la modération et la pagination interactive restent à intégrer dans Angular.

## Communication synchrone observée

Essai avec de vraies applications User, Forum, Eureka, Config Server et Gateway. Requête envoyée à la Gateway :

```json
{"categoryId":5,"authorId":1,"title":"Forum demo","content":"Publication de demonstration."}
```

Réponse HTTP 201 enregistrée :

```json
{"id":1,"categoryId":5,"categoryName":"Don de sang","authorId":1,"title":"Forum demo","content":"Publication de demonstration.","createdAt":"2026-12-08T12:53:33.2179482","status":"PUBLISHED","commentCount":0}
```

| Cas | GET côté User | POST côté Forum | X-Correlation-Id relevé dans les deux services |
|---|---:|---:|---|
| ACTIVE, ID 1 | 200 | 201 | 1a592e01-2567-4700-9d83-8854a9ec1fa5 |
| INACTIVE, ID 2 | 200 | 400 | 903178b5-c4a1-4fea-9893-8e4b27bba0dc |
| SUSPENDED, ID 3 | 200 | 400 | a2ea20cf-1dd0-469c-ab55-ed1c8abff9b6 |
| Absent, ID 999999 | 404 | 400 | 465f52bd-ec9a-4d63-895e-060247ebde5a |
| Instance User du banc arrêtée | connexion refusée | 503 | Aucun processus User pour recevoir l’appel |

```text
Forum  ---> GET http://user-service/api/users/1 correlation=[1a592e01-2567-4700-9d83-8854a9ec1fa5]
User   GET /api/users/1 HTTP 200 correlation=1a592e01-2567-4700-9d83-8854a9ec1fa5
Forum  <--- HTTP 200 (277 ms) correlation=[1a592e01-2567-4700-9d83-8854a9ec1fa5]
```

La projection reçue était `{"id":1,"role":"VOLUNTEER","status":"ACTIVE"}`. Après l’ensemble des tentatives, GET /api/forum/posts a renvoyé HTTP 200 et `totalElements=1`. Le corps incomplet, le statut inconnu, le délai dépassé et le 503 amont ont aussi été exercés avec le serveur HTTP de test de Forum. Aucun timeout n’a été provoqué sur le véritable User.

## Message Event, redélivrance et campagne Blood

Corps lu sur une queue d’observation AMQP privée, liée à `medilink.events` avant la publication. Routing key : `medilink.event-volunteer.health-event.published.v1`.

```json
{"eventId":"62df61ac-0222-47f7-997b-123f2363da81","eventType":"HealthEventPublished","occurredAt":"2026-12-08T12:03:40.221934300Z","schemaVersion":1,"healthEventId":1,"healthEvent":{"type":"BLOOD_DONATION","title":"Collecte fictive Newman","description":null,"city":"Tunis","location":null,"startDate":"2026-12-15T12:03:39","endDate":"2026-12-16T12:03:39","capacity":10,"organizerId":4}}
```

| Preuve | Résultat observé |
|---|---|
| Outbox PostgreSQL Event | Même UUID, published_at = 2026-12-08T12:03:40.537Z |
| Queue Forum | `medilink.forum.health-events.v1`, UUID reçu à 13:03:40 heure locale |
| Inbox PostgreSQL Forum | Même UUID, post_id = 2 |
| GET /api/forum/posts/2 via Gateway | HTTP 200, « Événement : Collecte fictive Newman », auteur 4, catégorie « Don de sang », PUBLISHED |
| Queue Blood | `medilink.blood-donation.events.v1`, campagne 1, sourceEventId 1, statut PLANIFIEE |
| Rejeu du corps à Forum | Deux publications avant et après le rejeu, doublon journalisé |
| Redélivrance par le broker | Après nack avec requeue, indicateur AMQP redelivered=true vérifié. Forum a repris le message, journalisé le doublon et vidé la file prête. PostgreSQL conservait deux publications et le même lien vers le post 2 |
| Message invalide ciblé vers Forum | Corps `{"schemaVersion":99}` retrouvé en DLQ, x-death.reason = rejected, journal « Retries exhausted » |

La réservation de l’UUID utilise `INSERT … ON CONFLICT (id) DO NOTHING` dans la transaction qui crée la publication et enregistre sa référence. Les nouvelles enveloppes apportent le snapshot du producteur. Le repli Feign reste utilisable pour les anciennes enveloppes. Le producteur Event et le consommateur Blood sont inchangés.

## Exécutions et non-régression

Java 17.0.20.1, Maven 3.9.11, Node 24.18.0 et npm 11.16.0. Les commandes Maven ont conservé tous les tests activés. Une première résolution des dépendances Event a échoué ; la relance avec IPv4 a abouti.

| Module | Réussis | Ignorés par le module | Échecs |
|---|---:|---:|---:|
| Eureka | 1 | 0 | 0 |
| Config Server | 1 | 0 | 0 |
| API Gateway | 1 | 0 | 0 |
| User | 1 | 0 | 0 |
| Event & Volunteer | 4 | 9 | 0 |
| Blood Donation | 8 | 1 | 0 |
| Forum | 30 | 0 | 0 |

Les dix cas ignorés portent l’annotation Testcontainers `disabledWithoutDocker=true`. Le moteur Docker était indisponible. RabbitMQ, PostgreSQL et MariaDB ont été exécutés localement sur des ports distincts pour l’essai métier. Les deux modèles Compose (User + surcharge RDV, et infrastructure commune) passent `config --quiet`. Le lanceur passe `python -m py_compile`. Son démarrage complet sous Docker et les bases MySQL 8 de Compose restent à vérifier.

- **Newman Forum–User** : huit requêtes, quatre assertions nommées, aucun échec. **Newman Event–User–Blood** : huit requêtes, dont une relecture de campagne, dix assertions, aucun échec. L’organisateur absent a été refusé et la publication avec l’organisateur actif a réussi.
- **RDV** : `npm ci` et build TypeScript réussis. POST /api/appointments a donné 201, GET /api/appointments/1 a donné 200. Deux profils fictifs ont été enrichis par le véritable User, et RabbitMQ a reçu `appointment.created` sur l’exchange RDV. Le service RDV accepte les rôles VOLUNTEER de ces profils de test. Sa validation des rôles et son mécanisme de repli existant sont hors de cette modification.
- **Registre et routage** : les cinq noms métier étaient simultanément enregistrés avec CONFIG-SERVER et API-GATEWAY. Les cinq routes de lecture ont répondu via la Gateway. Les journaux confirment le chargement des profils Forum depuis Config Server.
- **Angular** : `npm ci` et build de production réussis. Chrome headless a ouvert /forum et rendu l’état vide issu de l’API. Le CSS préexistant de la barre latérale dépasse de 1,03 kB son budget d’avertissement. Les parcours interactifs de consultation et de disponibilité n’ont pas fait l’objet d’un test navigateur complet.

Les traces de la séance restent localement sous `forum-service/target/` : real-results.json, real-forum-service.log et real-user-service.log pour les refus synchrones, full-results.json et full-*.log pour le banc commun, redelivery.log pour la redélivrance. Les preuves portables figurent ci-dessus.

## Audit et publication

Gitleaks 8.30.1, en mode redact, a examiné les trois commits de `HEAD..MERGE_HEAD` et les fichiers destinés au dépôt. Aucun résultat signalé. La revue des noms exclut .env privés, bases, journaux, target, node_modules et clés privées. Les exemples et anciens réglages autonomes contiennent des valeurs de démonstration ; les secrets du démarrage commun sont injectés localement. Le seul marqueur de dépôt trouvé est .git/HEAD à la racine. Les contrôles de whitespace et de conflits sont décrits ci-dessous. Un scan automatisé ne certifie pas l’absence de données personnelles dans toutes les révisions historiques du projet.

Le guide [DEMO_FORUM_USER.md](DEMO_FORUM_USER.md) contient les commandes exactes de construction, de démarrage, les requêtes Postman, les contrôles de queues et les lectures SQL.

La vérification en lecture seule de GitHub a retrouvé la base `integration/medilink-with-rdv` au SHA initial. La branche compare `integration/medilink-with-forum` existe localement et n’était pas publiée. **Commandes proposées uniquement après autorisation explicite** :

```powershell
git status
git diff --cached --check
git diff --name-only --diff-filter=U
git rev-parse HEAD MERGE_HEAD
git commit -m "Intégrer Forum à User et aux événements de santé"
git push -u origin integration/medilink-with-forum
gh pr create --draft --base integration/medilink-with-rdv --head integration/medilink-with-forum --title "Intégration Forum–User et Event–Forum" --body-file docs/FORUM_USER_INTEGRATION_REPORT.md
```

Sur GitHub, les mêmes branches peuvent être choisies dans **Compare & pull request** puis **Create draft pull request**. Aucun commit, push ou changement de branche distante n’a été effectué pendant cette mission.

## Fichiers de l’intégration

L’import initial de la branche Forum se retrouve avec `git diff --cached --name-status HEAD -- forum-service` pendant la fusion. Les chemins suivants recensent les adaptations et ajouts au-delà de l’import initial, y compris les dix fichiers repris.

- `api-gateway/src/main/resources/application.yml`
- `appointment-service/src/config/rabbitmq.ts`
- `config-server/src/main/resources/config/forum-service-integration.yml`
- `docker/rdv-demo.yml`
- `docs/DEMO_FORUM_USER.md`
- `docs/FORUM_USER_INTEGRATION_REPORT.md`
- `docs/Forum-User.postman_collection.json`
- `docs/run-integration.py`
- `forum-service/pom.xml`
- `forum-service/src/main/java/com/medilink/forum/client/DemoFeignConfig.java`
- `forum-service/src/main/java/com/medilink/forum/client/UserClient.java`
- `forum-service/src/main/java/com/medilink/forum/dto/UserSummary.java`
- `forum-service/src/main/java/com/medilink/forum/exception/ExternalServiceException.java`
- `forum-service/src/main/java/com/medilink/forum/exception/GlobalExceptionHandler.java`
- `forum-service/src/main/java/com/medilink/forum/integration/HealthEventPublishedListener.java`
- `forum-service/src/main/java/com/medilink/forum/integration/VolunteerDomainEvent.java`
- `forum-service/src/main/java/com/medilink/forum/repository/ProcessedMessageRepository.java`
- `forum-service/src/main/java/com/medilink/forum/service/FeignUserValidationService.java`
- `forum-service/src/main/java/com/medilink/forum/service/HealthEventDiscussionService.java`
- `forum-service/src/main/resources/application-integration.yml`
- `forum-service/src/main/resources/application-user-demo.yml`
- `forum-service/src/main/resources/application.yml`
- `forum-service/src/test/java/com/medilink/forum/ForumUserIntegrationTest.java`
- `forum-service/src/test/java/com/medilink/forum/service/FeignUserValidationServiceTest.java`
- `forum-service/src/test/java/com/medilink/forum/service/HealthEventDiscussionServiceTest.java`
- `frontend/src/app/app.routes.ts`
- `frontend/src/app/components/appointments-hub/appointments-hub.component.ts`
- `frontend/src/app/components/dashboard/dashboard.component.ts`
- `frontend/src/app/components/forum.component.ts`
- `frontend/src/app/components/sidebar/sidebar.component.ts`
- `frontend/src/app/services/appointment.service.ts`
- `frontend/src/app/services/availability.service.ts`
- `frontend/src/app/services/consultation.service.ts`
