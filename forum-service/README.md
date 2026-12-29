# forum-service — Microservice Forum & Communauté (MediLink)

**Responsable : Étudiant 4**
Espace d'entraide où les utilisateurs posent des questions et échangent sur des sujets de santé.

| Élément | Valeur |
|---|---|
| Port | `8084` |
| Base de données | PostgreSQL `forum_db` |
| Swagger UI | http://localhost:8084/swagger-ui.html |
| Spring Boot / Java | 3.5.6 / 17 (Spring Cloud 2025.0.0) |

## Entités

| Entité | Attributs |
|---|---|
| `ForumCategory` | id, name, description |
| `ForumPost` | id, categoryId, authorId, title, content, createdAt, status |
| `ForumComment` | id, postId, authorId, content, createdAt, updatedAt |
| `PostReport` | id, postId, reporterId, reason, status, createdAt |

Relations : `ForumCategory 1–N ForumPost`, `ForumPost 1–N ForumComment`, `ForumPost 1–N PostReport`.
`authorId` et `reporterId` viennent du microservice Utilisateur (aucune clé étrangère vers une autre base).

Statuts d'un post : `PUBLISHED`, `CLOSED`, `HIDDEN`, `DELETED`. Statuts d'un signalement : `PENDING`, `ACCEPTED`, `REJECTED`.

## Avancement

| Étape | Travail | Où |
|---|---|---|
| 1 | Spring Boot + PostgreSQL + Docker | `pom.xml`, `application.yml`, `Dockerfile`, `docker-compose.yml` |
| 2 | 4 entités JPA | `entity/` |
| 3 | 4 repositories | `repository/` (+ `ForumPostSpecifications` pour la recherche) |
| 4 | 4 services | `service/` |
| 5 | Règles métier | services + `exception/` (voir ci-dessous) |
| 6 | DTO + controllers REST | `dto/`, `mapper/`, `controller/` |
| 7 | Swagger + tests Postman | `OpenApiConfig`, `postman/MediLink-Forum.postman_collection.json` |
| 8 | Eureka + OpenFeign | `client/UserClient`, `FeignUserValidationService` |
| 9 | RabbitMQ : publication `medilink.events`, notifications, republication des événements de santé | `event/`, `integration/`, `RabbitMQConfig` |
| 10–12 | API Gateway, Keycloak, PR | à faire avec les modules communs (`api-gateway`, sécurité) |

## Règles métier (étape 5)

- Nom de catégorie unique (sans tenir compte de la casse) ; une catégorie qui contient des publications ne peut pas être supprimée.
- Une publication est créée en `PUBLISHED` ; seule la personne qui l'a écrite peut la modifier, la fermer ou la supprimer (suppression logique → `DELETED`).
- Une publication `HIDDEN` ou `DELETED` est introuvable (404) côté public et n'est plus modifiable.
- On ne commente qu'une publication `PUBLISHED` (pas `CLOSED`) ; seul l'auteur d'un commentaire le modifie ou le supprime.
- Signalement : interdit sur sa propre publication, une seule fois par utilisateur et par publication (409).
- À partir de **3** signalements en attente (`forum.moderation.auto-hide-threshold`), la publication passe automatiquement en `HIDDEN`.
- Modération : accepter un signalement masque la publication et accepte les autres signalements en attente ; `DELETED` est un état final.

Erreurs renvoyées au format JSON : 400 (validation / règle métier), 403 (pas l'auteur), 404, 409 (doublon), 503 (user-service injoignable).

## Endpoints

| Méthode | URL | Rôle |
|---|---|---|
| GET/POST | `/api/forum/categories` | lister / créer |
| GET/PUT/DELETE | `/api/forum/categories/{id}` | détail / modifier / supprimer |
| GET | `/api/forum/posts?q=&categoryId=&authorId=&page=&size=` | recherche paginée |
| POST | `/api/forum/posts` | créer |
| GET/PUT/DELETE | `/api/forum/posts/{id}` | détail / modifier / supprimer (`X-User-Id`) |
| PATCH | `/api/forum/posts/{id}/close` | fermer (`X-User-Id`) |
| GET/POST | `/api/forum/posts/{postId}/comments` | lister / commenter |
| PUT/DELETE | `/api/forum/comments/{id}` | modifier / supprimer (`X-User-Id`) |
| POST | `/api/forum/posts/{postId}/reports` | signaler |
| GET | `/api/forum/moderation/reports?status=` | file de modération |
| GET | `/api/forum/moderation/posts/{postId}/reports` | signalements d'un post |
| PATCH | `/api/forum/moderation/reports/{id}` | `{"status":"ACCEPTED"\|"REJECTED"}` |
| GET | `/api/forum/moderation/posts?status=HIDDEN` | tous les posts, tous statuts |
| PATCH | `/api/forum/moderation/posts/{id}/status` | `{"status":"PUBLISHED", "reason":"..."}` |
| DELETE | `/api/forum/moderation/comments/{id}` | supprimer un commentaire |

> En attendant Keycloak (étape 11), l'utilisateur courant est passé dans l'en-tête **`X-User-Id`**. Il sera remplacé par l'identifiant lu dans le JWT, et `/api/forum/moderation/**` sera réservé au rôle MODERATOR/ADMIN.

## Lancer le service

**Tout dans Docker** (PostgreSQL + RabbitMQ + service) :
```bash
cd forum-service
docker compose up -d --build
```

**Depuis IntelliJ** : démarrer seulement la base et RabbitMQ, puis lancer `ForumServiceApplication` :
```bash
docker compose up -d forum-db rabbitmq
```
Par défaut le service se connecte à `localhost:5434/forum_db` (medilink / medilink), la base du `docker-compose.yml` autonome du forum. Cinq catégories de santé sont créées au premier démarrage.

**Tests** : `mvnw test` (Windows : `mvnw.cmd test`) — tests unitaires des règles métier + scénario complet sur H2.

**Postman** : importer `postman/MediLink-Forum.postman_collection.json` et lancer la collection avec le Runner (les dossiers 1 → 6 s'enchaînent).

## Communication entre microservices

Tout est désactivé par défaut pour que le service démarre seul ; on l'active par variables d'environnement.

| Variable | Défaut | Effet |
|---|---|---|
| `EUREKA_ENABLED` | `false` | s'enregistre auprès d'Eureka (`EUREKA_URL`, défaut `http://localhost:8761/eureka/`) |
| `USER_VALIDATION_ENABLED` | `false` | vérifie `authorId`/`reporterId` via OpenFeign : `GET /api/users/{id}` sur `user-service` |
| `USER_SERVICE_URL` | vide | URL directe de user-service (vide = résolution par Eureka) |
| `FORUM_EVENTS_ENABLED` | `false` (`true` dans docker-compose) | publie / consomme les événements RabbitMQ |
| `EVENT_VOLUNTEER_SERVICE_URL` | vide | URL directe de event-volunteer-service (vide = Eureka) |
| `FORUM_HEALTH_EVENTS_ENABLED` | `true` | republie les événements de santé en discussions (si RabbitMQ actif) |
| `RABBITMQ_USERNAME` / `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | `guest` | identifiants du broker partagé |

### Relations asynchrones (RabbitMQ)

Exchange topic **commun à l'équipe : `medilink.events`**, clés `medilink.<service>.<ressource>.<action>.v1`
(même convention que event-volunteer-service). Messages JSON envoyés **après le commit** : la requête HTTP n'attend aucun autre service.

```
forum-service ──publie──▶ medilink.events ──▶ Événement & Volontariat  (FORUM_POST_CREATED)
                                          └─▶ Notification            (file medilink.notification.forum.v1)
event-volunteer ─publie─▶ medilink.events ──▶ forum-service           (HealthEventPublished → discussion auto)
```

**A. Ce que le forum publie**

| `eventType` | Clé de routage | Quand | Champs utiles |
|---|---|---|---|
| `FORUM_POST_CREATED` | `medilink.forum.post.created.v1` | nouvelle discussion | `postId`, `authorId`, `title`, `category` |
| `FORUM_COMMENT_ADDED` | `medilink.forum.comment.added.v1` | nouveau commentaire | `postId`, `commentId`, `authorId` |
| `FORUM_REPLY_RECEIVED` | `medilink.forum.reply.received.v1` | l'auteur d'une discussion reçoit une réponse | `recipientId` = auteur du post |
| `FORUM_POST_REPORTED` | `medilink.forum.post.reported.v1` | signalement | `postId`, `reporterId`, `reason`, `pendingReports` |
| `FORUM_POST_STATUS_CHANGED` | `medilink.forum.post.status-changed.v1` | fermeture, masquage, suppression, republication | `recipientId`, `oldStatus`, `newStatus` |

Chaque message contient aussi `eventId` (UUID, pour la déduplication), `occurredAt`, `schemaVersion` (1) et `source` (`forum-service`). Exemple :

```json
{ "eventId": "5d0c…", "eventType": "FORUM_POST_CREATED", "occurredAt": "2026-12-01T13:00:00Z", "schemaVersion": 1,
  "source": "forum-service", "postId": 101, "authorId": 15, "title": "Campagne de don de sang", "category": "Don de sang" }
```

**B. Notifications** — le forum déclare la file durable **`medilink.notification.forum.v1`**, liée aux 5 clés ci-dessus.
Le futur service Notification n'a qu'à la consommer (`recipientId` indique qui prévenir pour une réponse ou un changement de statut).

**C. Ce que le forum consomme : republication des événements de santé**

| File | Liaison | DLQ |
|---|---|---|
| `medilink.forum.health-events.v1` | `medilink.event-volunteer.health-event.published.v1` | `medilink.forum.health-events.v1.dlq` |

Quand event-volunteer-service publie un événement (`HealthEventPublished`), le forum :
1. ignore le message si son `eventId` est déjà dans la table `forum_processed_message` (déduplication) ;
2. lit le détail par **OpenFeign** : `GET /api/events/{id}` sur `event-volunteer-service` ;
3. crée la discussion « Événement : *titre* » (catégorie **Don de sang** pour `BLOOD_DONATION`, sinon **Santé générale**, auteur = organisateur) ;
4. publie à son tour `FORUM_POST_CREATED`.

Si event-volunteer-service ne répond pas, une discussion générique « Nouvel événement de santé n°X » est créée. Un message invalide ou en échec répété (3 tentatives) part dans la DLQ.

**Tester sans le service Événement** : RabbitMQ Management → *Exchanges* → `medilink.events` → *Publish message* avec la clé
`medilink.event-volunteer.health-event.published.v1` et le corps
`{"eventId":"11111111-1111-1111-1111-111111111111","eventType":"HealthEventPublished","occurredAt":"2026-12-01T10:00:00Z","schemaVersion":1,"healthEventId":42}`,
puis `GET /api/forum/posts?q=Événement` dans Swagger.

## Intégration MediLink (branche `integration/medilink-with-forum`)

Le forum est lancé avec le reste de la plateforme par `start-demo.cmd` (voir `docs/FORUM_INTEGRATION.md`).

| Élément | Valeur en intégration |
|---|---|
| Port | `8084`, enregistré dans Eureka sous `FORUM-SERVICE` |
| Gateway | `http://localhost:9000/api/forum/**` → `lb://forum-service` |
| Base | `forum_demo` dans le PostgreSQL partagé (`localhost:5433`, conteneur `medilink-event-postgres`) |
| RabbitMQ | broker partagé `medilink-event-rabbitmq`, identifiants de `docker/.env` |
| OpenFeign | `user-service` réel : `status` doit valoir `ACTIVE` (`INACTIVE` / `SUSPENDED` → 400) |
| Consomme | `HealthEventPublished` v1 avec la photographie `healthEvent` (sans rappel HTTP) |

## Config Server

Le forum est client du Config Server de l'équipe (`spring-cloud-starter-config`) :

- import optionnel : `spring.config.import=optional:configserver:http://localhost:8888` (variable `CONFIG_IMPORT`) ;
- fichier central : `config-server/src/main/resources/config/forum-service.yml` (seuil de modération, exchange et files RabbitMQ, catégories, délais OpenFeign) ;
- vérification : `GET http://localhost:8888/forum-service/default`, puis `GET /api/forum/settings` → `"configSource": "config-server"` (ou `local` si le Config Server est éteint) ;
- le Config Server et le forum sont tous deux enregistrés dans Eureka (`CONFIG-SERVER`, `FORUM-SERVICE`).

## Modération IA des commentaires

Chaque commentaire est analysé automatiquement (NLP + modèle de Machine Learning bayésien naïf + IA générative facultative) :
score de toxicité 0-100, niveau Aucune / Faible / Moyenne / Élevée. À partir de 50, il est signalé (`FLAGGED`) : l'auteur
reçoit un avertissement, le commentaire est masqué aux autres membres, et un administrateur le valide ou le supprime
(`/api/forum/moderation/comments`). Détails : [docs/MODERATION_IA.md](../docs/MODERATION_IA.md).
