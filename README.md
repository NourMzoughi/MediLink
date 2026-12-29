# MediLink
MediLink is a web-based medical appointment management platform that connects patients and doctors, allowing patients to search for doctors, book appointments, and receive notifications. Built using a microservices architecture.

## Démonstration User, Event & Volunteer et Blood Donation

La Gateway commune écoute sur 9000. User utilise MySQL sur 3307 et sert les profils sur 8081. Event (8087) valide ces profils via OpenFeign. Blood Donation (8085) reçoit les collectes publiées via RabbitMQ.

- [Démarrer la démo et suivre les requêtes](docs/DEMO_SYNCHRONE_ASYNCHRONE.md)
- [Résultats de l’intégration User](docs/USER_SERVICE_INTEGRATION_REPORT.md)
- [Rapport historique Event et Blood](docs/EVENT_BLOOD_INTEGRATION_REPORT.md)

## Intégration Keycloak — séance 8

- [Guide de démarrage pour l'équipe](docs/KEYCLOAK_TEAM_GUIDE.md)
- [Infrastructure et realm](docs/KEYCLOAK_SETUP.md)
- [Sécurité Gateway et Event](docs/KEYCLOAK_SECURITY_REPORT.md)
- [Intégration Angular](docs/KEYCLOAK_ANGULAR_SETUP.md)
- [Démonstration des quatre rôles](docs/DEMO_KEYCLOAK_ANGULAR.md)
- [Rapport final de séance](docs/SESSION_8_FINAL_REPORT.md)
- [Synchronisation User et Forum, droits et tests 8.12A](docs/TEAM_KEYCLOAK_SYNC_REPORT.md)

## Dossier médical et documents

[Configuration, contrats et tests MS5](docs/MS5-INTEGRATION.md)
- [Validation complète MS5 et Forum IA (8.13)](docs/FULL_TEAM_INTEGRATION_REPORT.md)

## Facturation — étape 8.14

- [Rapport et procédure Billing](docs/BILLING_INTEGRATION_REPORT.md)
- Angular : /billing (ADMIN, PATIENT propriétaire). Billing écoute sur 8091, MySQL fictif indépendant sur 13311.

## Événements & bénévolat — étape 8.15A

- [Recherche, statistiques, exports et démonstration](docs/EVENT_ADVANCED_815A_REPORT.md)
- [Collection Postman complémentaire](docs/Event-Advanced-815A.postman_collection.json)
