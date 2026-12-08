## Validation collective Event & Volunteer, Blood Donation et Gateway

Cette branche assemble les deux branches métier et réutilise Eureka, Config
Server et la Gateway WebFlux de la branche Blood Donation. L’accès commun
passe par le port 9000, avec Event sur 8087 et Blood sur 8085. Les routes résolvent
les services par Eureka. Les deux services partagent le broker et conservent leurs
bases distinctes.

Le rapport `docs/EVENT_BLOOD_INTEGRATION_REPORT.md` donne les UUID, les preuves
PostgreSQL/H2, les résultats Maven/Newman et les commandes de démonstration.
Le service Utilisateur est encore simulé. Demande de revue collective avant fusion.
