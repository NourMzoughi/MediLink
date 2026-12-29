# MediLink — User Service

Microservice de gestion des utilisateurs et de leurs profils (Patients, Médecins, Bénévoles, Administrateurs) pour la plateforme **MediLink**.

## Technologies

- Java 17
- Spring Boot 4.2.0
- Spring Cloud 2026.0.0 (Config Client, Eureka Discovery Client)
- Spring Data JPA + MariaDB / MySQL (`medilink_users`)
- Spring AMQP / RabbitMQ (publication asynchrone sur `medilink.events`)
- Spring Security OAuth2 Resource Server (Keycloak JWT + rôles)
- Jakarta Validation
- SpringDoc OpenAPI / Swagger UI (`3.2.1`)

## Sécurité Keycloak (JWT & rôles)

Lorsque `user.security.enabled=true` (`USER_SECURITY_ENABLED=true`), `user-service` valide les jetons JWT émis par Keycloak (`realm: medilink`, port `8180`) et applique les rôles `ADMIN`, `DOCTOR`, `PATIENT`, `VOLUNTEER` :
- Démarrer Keycloak : `docker compose -f ../docker/keycloak-demo.yml up -d --wait`
- Console Keycloak : `http://localhost:8180` (`admin` / `admin`)
- Nouvel endpoint profil connecté : `GET /api/users/me` (retourne le profil correspondant au `sub` Keycloak du token)

## Messagerie asynchrone (RabbitMQ)

Lorsque `user.events.enabled=true` (`USER_EVENTS_ENABLED=true`), `user-service` publie des événements JSON versionnés (`schemaVersion=1`) sur l'exchange topic `medilink.events` après validation de la transaction :
- `medilink.user.profile.created.v1` (`USER_CREATED`)
- `medilink.user.profile.updated.v1` (`USER_UPDATED`)
- `medilink.user.status.changed.v1` (`USER_STATUS_CHANGED`)
- `medilink.user.profile.deleted.v1` (`USER_DELETED`)

File dédiée : `medilink.notification.user.v1` (DLQ : `medilink.notification.user.v1.dlq`).

## Prérequis & ordre de démarrage

1. **MySQL / MariaDB** (XAMPP) démarré sur le port `3306` avec la base `medilink_users`
2. **Eureka Server** démarré sur le port `8761` (`http://localhost:8761`)
3. **Config Server** démarré sur le port `8888` (`http://localhost:8888/user-service/default`)
4. **User Service** démarré sur le port `8081`

## Docker

Un `Dockerfile` multi-stage (Java 17) et un fichier `docker-compose.yml` autonome sont disponibles dans `user-service/` :
```powershell
docker build -t medilink-user-service:latest .
docker compose up -d --build
```

## Swagger UI

- Documentation interactive : `http://localhost:8081/swagger-ui/index.html`
- Spécification OpenAPI : `http://localhost:8081/v3/api-docs`

## Endpoints principaux

### Utilisateurs (`/api/users`)
- `POST /api/users` — Créer un utilisateur
- `GET /api/users` — Lister tous les utilisateurs
- `GET /api/users/{id}` — Consulter un utilisateur par ID
- `GET /api/users/email/{email}` — Rechercher un utilisateur par email
- `PUT /api/users/{id}` — Mettre à jour un utilisateur
- `DELETE /api/users/{id}` — Supprimer un utilisateur

### Patients (`/api/patients`)
- `POST /api/patients` — Créer un profil patient
- `GET /api/patients` — Lister tous les profils patients
- `GET /api/patients/{id}` — Consulter un profil patient par ID
- `GET /api/patients/user/{userId}` — Consulter un profil patient par ID utilisateur
- `PUT /api/patients/{id}` — Mettre à jour un profil patient
- `DELETE /api/patients/{id}` — Supprimer un profil patient

### Médecins (`/api/doctors`)
- `POST /api/doctors` — Créer un profil médecin
- `GET /api/doctors` — Lister tous les profils médecins
- `GET /api/doctors/{id}` — Consulter un profil médecin par ID
- `GET /api/doctors/user/{userId}` — Consulter un profil médecin par ID utilisateur
- `GET /api/doctors/specialty/{specialty}` — Rechercher des médecins par spécialité
- `PUT /api/doctors/{id}` — Mettre à jour un profil médecin
- `DELETE /api/doctors/{id}` — Supprimer un profil médecin

### Bénévoles (`/api/volunteers`)
- `POST /api/volunteers` — Créer un profil bénévole
- `GET /api/volunteers` — Lister tous les profils bénévoles
- `GET /api/volunteers/{id}` — Consulter un profil bénévole par ID
- `GET /api/volunteers/user/{userId}` — Consulter un profil bénévole par ID utilisateur
- `PUT /api/volunteers/{id}` — Mettre à jour un profil bénévole
- `DELETE /api/volunteers/{id}` — Supprimer un profil bénévole
