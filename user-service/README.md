# MediLink — User Service

Microservice de gestion des utilisateurs et de leurs profils (Patients, Médecins, Bénévoles, Administrateurs) pour la plateforme **MediLink**.

## Technologies

- Java 17
- Spring Boot 4.2.0
- Spring Cloud 2026.0.0 (Config Client, Eureka Discovery Client)
- Spring Data JPA + MariaDB / MySQL (`medilink_users`)
- Jakarta Validation
- SpringDoc OpenAPI / Swagger UI (`3.2.1`)

## Prérequis & ordre de démarrage

1. **MySQL / MariaDB** (XAMPP) démarré sur le port `3306` avec la base `medilink_users`
2. **Eureka Server** démarré sur le port `8761` (`http://localhost:8761`)
3. **Config Server** démarré sur le port `8888` (`http://localhost:8888/user-service/default`)
4. **User Service** démarré sur le port `8081`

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
