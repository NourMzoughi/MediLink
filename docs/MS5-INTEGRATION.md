# Dossier médical et documents

Le module Angular se trouve dans Dossiers Médicaux, route `/medical-documents/records`.
Le rôle ADMIN est requis par le frontend, la Gateway et le service. Le service vérifie également le profil ADMIN actif associé au sub via User. Les autres rôles restent refusés jusqu’à la définition d’une politique d’accès patient/médecin. Le backend
vérifie la signature du JWT Keycloak, son expiration, son émetteur et son audience
`medilink-api`. Swagger propose Authorize avec un jeton Bearer.

## Démonstration Windows

Suivre [le guide collectif](KEYCLOAK_TEAM_GUIDE.md) pour démarrer Keycloak,
construire les JAR Java 17 et préparer les deux modules npm. Le script de test
utilise les JAR de target et le répertoire dist de appointment-service.
Lancer une seule des commandes depuis la racine du dépôt.

```powershell
# Test complet des services avec des bases temporaires, sans frontend
python -u docs/run-keycloak-security.py --ms5
# Même test si les ports de développement sont occupés (+10000, sauf Keycloak)
python -u docs/run-keycloak-security.py --ms5 --parallel
# Démonstration interactive sur les ports ordinaires avec Angular
python -u docs/run-keycloak-security.py --angular-demo --background
```

En mode interactif, ouvrir http://localhost:4200 avec le profil ADMIN.
L’API passe par http://localhost:9000/api/medical-records.
Swagger direct est disponible sur http://localhost:8086/swagger-ui.html.
Le test utilise des données fictives, crée une consultation et conserve sa note automatique
dans la base temporaire. Le lanceur arrête ses conteneurs en conservant les volumes. Les volumes de travail habituels
ne sont pas utilisés.

## Contrats interservices

| Canal | Producteur ou cible | Contrat |
|---|---|---|
| OpenFeign | user-service | GET /internal/directory/{id} avec X-Directory-Key pour le nom et le rôle |
| OpenFeign | rdv-consultation-service | GET /api/consultations/{id}/reference renvoie uniquement l’identifiant ou 404 |
| RabbitMQ | User | medilink.events → medilink.user.profile.created.v1 → medical-record.patient-created |
| RabbitMQ | RDV | medical_events_exchange → consultation.completed → medical-record.consultation-completed |

La création d’un profil PATIENT crée un dossier si le patient n’en possède pas.
Une consultation reçue dans le champ data ajoute une note à partir du diagnostic.
Les profils créés avant le branchement de la file nécessitent un dossier manuel.
Le script démarre le consommateur avant les créations de profils.

## Configuration hors démonstration

Configurer SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME et
SPRING_DATASOURCE_PASSWORD pour PostgreSQL et SPRING_RABBITMQ_HOST,
SPRING_RABBITMQ_PORT, SPRING_RABBITMQ_USERNAME et SPRING_RABBITMQ_PASSWORD.
Utiliser le même MEDILINK_DIRECTORY_KEY que User. EUREKA_URL indique le registre.
APP_MESSAGING_RDV_EXCHANGE permet de suivre un changement d’exchange chez RDV.
Les données de démonstration propres à MS5 sont désactivées par défaut.

Le chatbot nécessite GROQ_API_KEY en environnement local. Le lanceur isolé neutralise cette clé et les fournisseurs Forum. Ne jamais publier
de secret ou de fichier téléversé. Utiliser uniquement des informations fictives
avec le chatbot, car ses appels peuvent envoyer des résultats à Groq.
