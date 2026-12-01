# MediLink · Event & Volunteer

Le service gère les événements de santé, les inscriptions, les missions et les candidatures. Il utilise Java 17, Spring Boot 4.2.0, Spring Cloud 2026.0.0, PostgreSQL 17 et RabbitMQ 4.2. Le serveur Eureka du dépôt est un module Maven autonome.

## Modèle et invariants

```mermaid
erDiagram
    HEALTH_EVENT ||--o{ EVENT_REGISTRATION : reçoit
    HEALTH_EVENT ||--o{ VOLUNTEER_MISSION : comporte
    VOLUNTEER_MISSION ||--o{ VOLUNTEER_APPLICATION : reçoit
    HEALTH_EVENT {
        bigint id PK
        bigint organizer_id
        string status
        int capacity
    }
    EVENT_REGISTRATION {
        bigint id PK
        bigint event_id FK
        bigint user_id
        string status
    }
    VOLUNTEER_MISSION {
        bigint id PK
        bigint event_id FK
        int required_volunteers
    }
    VOLUNTEER_APPLICATION {
        bigint id PK
        bigint mission_id FK
        bigint user_id
        string status
    }
```

Les couples `(event_id, user_id)` et `(mission_id, user_id)` sont uniques. Les identifiants Utilisateur sont externes. Une inscription en attente occupe une place à sa confirmation. Une candidature occupe une place à son acceptation. L’annulation permet de réactiver l’inscription ou la candidature existante.

Les écritures sérialisent les décisions sur un événement, puis sur sa mission si elle est concernée. Les annulations d’événement bloquent les nouvelles inscriptions, confirmations, candidatures et acceptations. Les statuts déjà enregistrés des inscriptions et candidatures sont conservés.

## Démarrage local et démonstration

Prérequis locaux pour la démonstration complète : Java 17, Docker Desktop, PowerShell, Python 3.9+, Node.js et npm. Lancer les commandes depuis `event-volunteer-service`.

1. Créer `../docker/.env` à partir de `../docker/.env.example` si nécessaire. Renseigner `POSTGRES_PASSWORD`, `RABBITMQ_USER` et `RABBITMQ_PASSWORD`. Pour un volume PostgreSQL existant, garder le mot de passe du rôle existant.

```powershell
docker compose --env-file ../docker/.env -f ../docker/docker-compose.yml up -d --wait
docker exec medilink-event-postgres pg_isready -U healthevent -d healthevent_db
# Une seule fois pour la démonstration
docker exec medilink-event-postgres createdb -U healthevent healthevent_demo
```

2. Démarrer Eureka dans un deuxième terminal.

```powershell
.\mvnw.cmd -f ../eureka-server/pom.xml spring-boot:run
```

3. Démarrer le mock Utilisateur dans un troisième terminal. Attendre le message d’enregistrement Eureka.

```powershell
python docs/user_service_mock.py
```

4. Démarrer Event & Volunteer dans la base de démonstration. Les valeurs sont chargées sans affichage. Le même schéma est initialisé dans `healthevent_db` si l’on utilise la connexion de développement par défaut.

```powershell
$env:EVENT_DB_URL = 'jdbc:postgresql://localhost:5433/healthevent_demo'
$env:EUREKA_INSTANCE_HOSTNAME = '127.0.0.1'
$medilinkCompose = docker compose --env-file ../docker/.env -f ../docker/docker-compose.yml config --format json | ConvertFrom-Json
$env:POSTGRES_PASSWORD = $medilinkCompose.services.postgres.environment.POSTGRES_PASSWORD
$env:RABBITMQ_USER = $medilinkCompose.services.rabbitmq.environment.RABBITMQ_DEFAULT_USER
$env:RABBITMQ_PASSWORD = $medilinkCompose.services.rabbitmq.environment.RABBITMQ_DEFAULT_PASS
Remove-Variable medilinkCompose
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=messaging-demo"
```

5. Importer la [collection](docs/postman/MediLink.postman_collection.json) et l’[environnement local](docs/postman/MediLink.local.postman_environment.json). Exécuter la collection dans l’ordre avec Runner ou Newman. Les dates et identifiants sont renseignés pendant le parcours sur la base fictive.

```powershell
npx --yes newman@6.2.3 run docs/postman/MediLink.postman_collection.json -e docs/postman/MediLink.local.postman_environment.json
```

| Interface locale | Adresse |
|---|---|
| Swagger UI | <http://localhost:8085/swagger-ui/index.html> |
| OpenAPI | <http://localhost:8085/v3/api-docs> |
| Eureka | <http://localhost:8761> |
| RabbitMQ Management | <http://localhost:15672> |

Le tableau de bord Eureka doit afficher `EVENT-VOLUNTEER-SERVICE` et `USER-SERVICE` en `UP`. RabbitMQ Management utilise les identifiants de `.env`. Après une publication via Swagger ou Newman, chercher le même UUID dans les lignes `RabbitMQ publication confirmée` et `RabbitMQ événement reçu` du journal Event & Volunteer.

Les valeurs surchargeables sont `EVENT_DB_URL`, `EVENT_DB_USER`, `POSTGRES_PASSWORD`, `EUREKA_URL`, `EUREKA_INSTANCE_HOSTNAME`, `EUREKA_BIND_ADDRESS`, `SERVER_BIND_ADDRESS`, `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER` et `RABBITMQ_PASSWORD`. Les valeurs hôte par défaut sont locales. Le port AMQP est 5672 et PostgreSQL est publié sur 5433.

### Redémarrer le consommateur de démonstration

Spring charge `DemoEventConsumer` et son `@RabbitListener` quand le profil `messaging-demo` est actif. Les queues sont durables et restent visibles dans RabbitMQ Management après l’arrêt de cette instance. Avec le profil Spring par défaut, l’application peut se connecter à RabbitMQ pour publier et la queue de démonstration peut afficher `Consumers: 0`.

Dans IntelliJ, renseigner `messaging-demo` dans **Active profiles** ou ajouter `--spring.profiles.active=messaging-demo` aux arguments de la configuration locale. Charger aussi les variables de l’étape 4, dont `EVENT_DB_URL` vers `healthevent_demo` et les identifiants RabbitMQ. Réserver ce profil à la démonstration et aux tests locaux.

Si une autre instance occupe déjà 8085, conserver cette instance et démarrer la démonstration sur 8086. Exécuter les affectations de variables de l’étape 4 dans le terminal de démonstration, puis utiliser le JAR de `clean package`.

```powershell
java -jar target/event-volunteer-service-0.0.1-SNAPSHOT.jar --server.port=8086 --spring.profiles.active=messaging-demo --logging.file.name=target/messaging-demo-8086.log
```

Ouvrir <http://localhost:8086/swagger-ui/index.html> ou régler `baseUrl` sur `http://localhost:8086` dans Postman. Vérifier que `Consumers` vaut au moins 1 sur `medilink.event-volunteer.demo.v1`. Après une publication, chercher le même UUID dans les lignes `RabbitMQ publication confirmée` et `RabbitMQ événement reçu` de `target/messaging-demo-8086.log`. Le compteur `Ack` du canal consommateur augmente après le traitement. Une queue vide peut afficher `idle` avec un consommateur connecté.

## API REST

| Méthode | Route | Opération | Succès |
|---|---|---|---|
| GET | `/api/events` | Lister les événements | 200 |
| GET | `/api/events/{id}` | Consulter un événement | 200 |
| POST | `/api/events` | Créer un événement DRAFT | 201 |
| PUT | `/api/events/{id}` | Modifier un événement | 200 |
| PATCH | `/api/events/{id}/status?status=…` | Publier, annuler ou terminer un événement | 200 |
| DELETE | `/api/events/{id}` | Supprimer un événement sans inscription ni mission | 204 |
| GET | `/api/registrations` | Lister les inscriptions | 200 |
| GET | `/api/registrations/{id}` | Consulter une inscription | 200 |
| POST | `/api/registrations` | Inscrire ou réactiver un participant | 201 |
| PATCH | `/api/registrations/{id}/confirm` | Confirmer une inscription selon la capacité | 200 |
| PATCH | `/api/registrations/{id}/cancel` | Annuler une inscription | 200 |
| GET | `/api/missions` | Lister les missions | 200 |
| GET | `/api/missions/{id}` | Consulter une mission | 200 |
| POST | `/api/missions` | Créer une mission au sein d’un événement | 201 |
| PUT | `/api/missions/{id}` | Modifier une mission | 200 |
| DELETE | `/api/missions/{id}` | Supprimer une mission sans candidature | 204 |
| GET | `/api/applications` | Lister les candidatures | 200 |
| GET | `/api/applications/{id}` | Consulter une candidature | 200 |
| POST | `/api/applications` | Déposer ou réactiver une candidature | 201 |
| PATCH | `/api/applications/{id}/accept` | Accepter une candidature selon les places disponibles | 200 |
| PATCH | `/api/applications/{id}/reject` | Refuser une candidature en attente | 200 |
| PATCH | `/api/applications/{id}/cancel` | Annuler une candidature | 200 |

Les erreurs JSON contiennent `timestamp`, `status`, `code`, `message`, `path` et `violations`. La liste `violations` donne le champ et le message pour les données invalides. Les erreurs de contrainte d’unicité ou de clé étrangère donnent 409. Les transitions impossibles donnent 400 ou 409 suivant la règle.

## Communication synchrone

```mermaid
sequenceDiagram
    participant C as Client API
    participant E as Event & Volunteer
    participant D as Eureka
    participant U as user-service
    participant P as PostgreSQL
    D-->>E: Registre des instances
    C->>E: Création, inscription ou candidature
    E->>U: GET /api/users/{id} via OpenFeign
    U-->>E: Identifiant et statut actif
    alt Utilisateur valide et actif
        E->>P: Transaction et verrous métier
        P-->>E: Validation de la transaction
        E-->>C: HTTP 201
    else Utilisateur ou service en erreur
        E-->>C: HTTP 404, 409, 502, 503 ou 504
    end
```

### Contrat Utilisateur proposé

`user-service` est vide sur les branches consultées. Le mock se déclare sous ce nom dans Eureka et expose `GET /api/users/{id}`. Un succès renvoie HTTP 200, `Content-Type: application/json` et `{"id":1001,"active":true}`. Le mock connaît les identifiants actifs 1001 à 1004 et l’identifiant inactif 1099. Les autres identifiants renvoient 404. Aucun rôle n’est exigé avant validation du contrat avec l’équipe Utilisateur.

| Situation | Résultat Event & Volunteer |
|---|---|
| Utilisateur introuvable | `404 USER_NOT_FOUND` |
| Utilisateur inactif | `409 USER_INACTIVE` |
| Corps illisible, incomplet ou identifiant incohérent | `502 USER_SERVICE_INVALID_RESPONSE` |
| Pas d’instance, échec de connexion ou service indisponible | `503 USER_SERVICE_UNAVAILABLE` |
| Délai dépassé | `504 USER_SERVICE_TIMEOUT` |

Les timeouts de connexion et de lecture sont de 1 s et 2 s. La vérification Feign intervient avant la transaction métier. La vérification est ponctuelle et ne constitue pas une transaction distribuée.

## Communication asynchrone

```mermaid
sequenceDiagram
    participant S as Service métier
    participant P as PostgreSQL
    participant O as Relais outbox
    participant R as RabbitMQ
    participant C as Consommateur de démonstration
    S->>P: Statut métier et insertion outbox dans une transaction
    P-->>S: Commit
    O->>P: Lire une ligne validée et verrouiller l’outbox
    O->>R: Publier le JSON persistant
    R-->>O: Confirmation et routage
    O->>P: Enregistrer published_at
    R->>C: Livraison
    C->>P: Insérer l’UUID dans l’inbox si absent
    C-->>R: Acquittement
```

L’exchange durable `medilink.events` utilise des clés `medilink.event-volunteer.<ressource>.<transition>.v1`. Le profil `messaging-demo` crée une queue durable `medilink.event-volunteer.demo.v1`, liée par `medilink.event-volunteer.*.*.v1`, et sa DLQ `medilink.event-volunteer.demo.v1.dlq`. Le consommateur journalise la réception et conserve un seul enregistrement par UUID. Après un échec, il réessaie deux fois, puis le broker route le message vers la DLQ.

| Type JSON | Suffixe de la clé avant `.v1` | Identifiants métier |
|---|---|---|
| `HealthEventPublished` | `health-event.published` | `healthEventId` |
| `HealthEventCancelled` | `health-event.cancelled` | `healthEventId` |
| `EventRegistrationConfirmed` | `event-registration.confirmed` | `healthEventId`, `registrationId`, `userId` |
| `EventRegistrationCancelled` | `event-registration.cancelled` | `healthEventId`, `registrationId`, `userId` |
| `VolunteerApplicationAccepted` | `volunteer-application.accepted` | `healthEventId`, `missionId`, `applicationId`, `userId` |
| `VolunteerApplicationRejected` | `volunteer-application.rejected` | `healthEventId`, `missionId`, `applicationId`, `userId` |
| `VolunteerApplicationCancelled` | `volunteer-application.cancelled` | `healthEventId`, `missionId`, `applicationId`, `userId` |

Chaque message contient `eventId` (UUID), `eventType`, `occurredAt` (UTC ISO 8601), `schemaVersion` (1) et les identifiants utiles. Une publication peut être répétée si le processus s’arrête après la confirmation RabbitMQ et avant le commit du relais. Les consommateurs dédupliquent par UUID. Les reprises ne garantissent pas l’ordre de livraison.

Le relais vérifie à la fois la confirmation du broker et l’absence de retour `mandatory`. Après dix échecs, la ligne et sa charge utile restent en base pour intervention. Hors démonstration, un consommateur doit déclarer sa propre liaison compatible. Pour reprendre un UUID après résolution de l’incident, remettre `attempts` à zéro et `next_attempt_at` à `now()` sur sa ligne encore non publiée. `MEDILINK_OUTBOX_ENABLED=false` suspend le relais et conserve l’écriture transactionnelle.

## Tests et intégrations restantes

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd clean package
```

Les tests Testcontainers démarrent une base PostgreSQL et un broker RabbitMQ dédiés. Sans Docker, les tests MockMvc/Mockito isolés restent exécutables et la suite Testcontainers est signalée comme ignorée. Le [rapport de validation](docs/TEST_REPORT.md) donne les résultats observés.

Le contrat Utilisateur reste à valider avec son équipe. Le consommateur de démonstration journalise les messages. L’intégration Notification, les règles de rétention pour l’outbox et l’inbox et la supervision du relais restent à préparer avant déploiement. La Gateway et Keycloak relèvent des étapes suivantes.
