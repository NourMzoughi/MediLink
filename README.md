# MediLink
MediLink is a web-based medical appointment management platform that connects patients and doctors, allowing patients to search for doctors, book appointments, and receive notifications. Built using a microservices architecture.

## Démonstration User, Event & Volunteer et Blood Donation

La Gateway commune écoute sur 9000. User utilise MySQL sur 3307 et sert les profils sur 8081. Event (8087) valide ces profils via OpenFeign. Blood Donation (8085) reçoit les collectes publiées via RabbitMQ.

- [Démarrer la démo et suivre les requêtes](docs/DEMO_SYNCHRONE_ASYNCHRONE.md)
- [Résultats de l’intégration User](docs/USER_SERVICE_INTEGRATION_REPORT.md)
- [Rapport historique Event et Blood](docs/EVENT_BLOOD_INTEGRATION_REPORT.md)
