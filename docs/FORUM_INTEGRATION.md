# Intégration du Forum (forum-service, port 8084)

## Démarrage

`start-demo.cmd` démarre aussi le forum après Event : base `forum_demo` créée dans le PostgreSQL
partagé, RabbitMQ partagé, Eureka, puis vérification de `GET /api/forum/categories` sur 8084 et via la Gateway 9000.
Construire le JAR une fois : `cd forum-service && .\mvnw.cmd clean package`.

## Config Server + Eureka

Le forum lit `forum-service.yml` sur le Config Server (8888) au démarrage, puis s'enregistre dans Eureka.
`GET http://localhost:8084/api/forum/settings` indique `"configSource": "config-server"` quand c'est le cas.

## Synchrone : Forum → User (OpenFeign + Eureka)

À chaque création de post, commentaire ou signalement, le forum appelle `GET /api/users/{id}` sur `user-service`
et **attend** la réponse :

| Réponse de User | Réponse du Forum |
|---|---|
| 200 `status=ACTIVE` | 201 : le post est créé |
| 200 `status=INACTIVE` ou `SUSPENDED` | 400 « Utilisateur … INACTIVE : action impossible » |
| 404 | 400 « Utilisateur … inexistant dans user-service » |
| User arrêté / absent d'Eureka | 503 « user-service injoignable » |

~~~powershell
$body = @{ categoryId = 1; authorId = 1; title = "Question sur le don de sang"; content = "Peut-on donner après un vaccin ?" } | ConvertTo-Json
Invoke-RestMethod -Method Post http://localhost:9000/api/forum/posts -ContentType 'application/json' -Body $body
~~~

## Asynchrone : exchange commun `medilink.events`

**Forum → Notification / Event** (publication après commit) : `medilink.forum.post.created.v1`,
`comment.added.v1`, `reply.received.v1`, `post.reported.v1`, `post.status-changed.v1`.
La file `medilink.notification.forum.v1` les accumule pour le futur service Notification.

**Event → Forum** : la file `medilink.forum.health-events.v1` (DLQ `…dlq`) est liée à
`medilink.event-volunteer.health-event.published.v1`. Quand une collecte passe à `PUBLISHED`, le forum crée
la discussion « Événement : *titre* » (catégorie *Don de sang* pour `BLOOD_DONATION`, auteur = organisateur)
à partir de la photographie `healthEvent` du message. Déduplication par `eventId` (table `forum_processed_message`).

~~~powershell
# après PATCH /api/events/{id}/status?status=PUBLISHED
Invoke-RestMethod "http://localhost:9000/api/forum/posts?q=Collecte"
docker exec medilink-event-postgres psql -U healthevent -d forum_demo -c "SELECT id, message_type, post_id FROM forum_processed_message"
docker exec medilink-event-rabbitmq rabbitmqctl list_queues name messages consumers
~~~
