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
| 9 | RabbitMQ + événements | `event/`, `RabbitMQConfig` |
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
Par défaut le service se connecte à `localhost:5433/forum_db` (medilink / medilink). Cinq catégories de santé sont créées au premier démarrage.

**Tests** : `mvnw test` (Windows : `mvnw.cmd test`) — tests unitaires des règles métier + scénario complet sur H2.

**Postman** : importer `postman/MediLink-Forum.postman_collection.json` et lancer la collection avec le Runner (les dossiers 1 → 6 s'enchaînent).

## Communication entre microservices

Tout est désactivé par défaut pour que le service démarre seul ; on l'active par variables d'environnement.

| Variable | Défaut | Effet |
|---|---|---|
| `EUREKA_ENABLED` | `false` | s'enregistre auprès d'Eureka (`EUREKA_URL`, défaut `http://localhost:8761/eureka/`) |
| `USER_VALIDATION_ENABLED` | `false` | vérifie `authorId`/`reporterId` via OpenFeign : `GET /api/users/{id}` sur `user-service` |
| `USER_SERVICE_URL` | vide | URL directe de user-service (vide = résolution par Eureka) |
| `FORUM_EVENTS_ENABLED` | `false` (`true` dans docker-compose) | publie les événements sur RabbitMQ |

**Événements RabbitMQ** — exchange topic `forum.exchange`, envoyés après le commit de la transaction :

| Clé de routage | Quand |
|---|---|
| `forum.post.created` | nouvelle publication |
| `forum.comment.added` | nouveau commentaire (contient `postAuthorId` pour notifier l'auteur) |
| `forum.post.reported` | nouveau signalement |
| `forum.post.status-changed` | fermeture, masquage, suppression, réaffichage |

Une file `forum.events.audit` (liée à `forum.#`) permet de voir les messages dans l'interface RabbitMQ (http://localhost:15672, guest/guest).
