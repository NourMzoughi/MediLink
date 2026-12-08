# Intégration Event & Volunteer, Blood Donation et Gateway

Validation locale du 1er décembre 2026, Java 17. Event & Volunteer utilise désormais
`SERVER_PORT` avec 8087 par défaut. Blood Donation conserve 8085. Une instance
par service a servi les tests. Les données fictives résident dans PostgreSQL
`healthevent_demo` et le fichier H2 dédié `blood-donation-service/data/integration/campaigns.mv.db`.

## Architecture

```mermaid
flowchart LR
    Client --> GW["Gateway WebFlux · 9000"]
    GW -->|lb Event| E["Event & Volunteer · 8087"]
    GW -->|lb Blood| B["Blood Donation · 8085"]
    GW --> D["Eureka · 8761"]
    E -->|Feign via Eureka| U["Mock Utilisateur · 8091"]
    E --> P["PostgreSQL · 5433 / outbox"]
    P --> R["Relais → RabbitMQ · 5672"]
    R -->|HealthEventPublished| B
    B --> H["H2 / inbox + campagne"]
    C["Config Server · 8888"] --> GW
    C --> B
```

```mermaid
sequenceDiagram
    participant E as Event
    participant P as PostgreSQL
    participant R as RabbitMQ
    participant B as Blood
    participant H as H2
    E->>P: Publication et outbox dans la même transaction
    E->>R: JSON persistant après commit
    R-->>E: Publisher confirm
    E->>P: published_at
    R->>B: Livraison sur la queue Blood
    B->>H: Inbox et campagne dans la même transaction
    H-->>B: Commit
    B-->>R: ACK
```

## Contrat et décisions métier

Le [contrat v1 et son exemple extrait de PostgreSQL](../event-volunteer-service/docs/messaging-contract.md)
décrivent la photographie additive `healthEvent`. L’exchange topic durable
`medilink.events` et la clé `medilink.event-volunteer.health-event.published.v1`
sont conservés. La queue dédiée `medilink.blood-donation.events.v1` reçoit les publications.
Après trois tentatives, le DLX direct `medilink.blood-donation.dlx` route vers
`medilink.blood-donation.events.v1.dlq`. La queue démo Event avait zéro consommateur
pendant le test. Les messages déjà routés vers les queues durables y restent disponibles.

Un événement BLOOD_DONATION crée une campagne DON_DE_SANG / PLANIFIEE. Le numéro
métier devient `sourceEventId`, unique et nullable pour les campagnes manuelles.
L’UUID de message est la clé primaire de l’inbox. La description est limitée à
1000 caractères, la ville remplace un lieu vide, et les dates conservent le jour
local. L’objectif de dons reste nul. Le consommateur n’émet aucun message.
L’annulation d’une campagne déjà liée à des dons reste à valider avec Blood.
Le remplacement du mock Utilisateur et la compatibilité du futur lecteur Forum
restent à vérifier avec leurs équipes. Chaque consommateur possède sa queue.
Un déploiement neuf nécessite des liaisons pour les autres transitions si leurs
publications doivent être confirmées comme routées.

## Requêtes et preuves de livraison

Les deux scénarios ci-dessous ont utilisé `POST /api/events` (201 DRAFT),
`PATCH /api/events/{id}/status?status=PUBLISHED` (200 PUBLISHED) et
`GET /api/campagnes`. Pour chacun, une seule campagne correspondait à la source.
Les compteurs sont relevés sur la queue Blood.

### Port 8087 · événement 6

Corps de création et réponses obtenues, dans l’ordre création, publication et campagne.

~~~json
{
  "request": {
    "title": "Collecte fictive c9f40d44",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:05",
    "endDate": "2026-12-09T18:06:05",
    "capacity": 24,
    "organizerId": 1001
  },
  "draft": {
    "id": 6,
    "title": "Collecte fictive c9f40d44",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:05",
    "endDate": "2026-12-09T18:06:05",
    "capacity": 24,
    "status": "DRAFT",
    "organizerId": 1001
  },
  "published": {
    "id": 6,
    "title": "Collecte fictive c9f40d44",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:05",
    "endDate": "2026-12-09T18:06:05",
    "capacity": 24,
    "status": "PUBLISHED",
    "organizerId": 1001
  },
  "campaign": {
    "id": 1,
    "titre": "Collecte fictive c9f40d44",
    "sourceEventId": 6,
    "description": "Collecte universitaire fictive",
    "type": "DON_DE_SANG",
    "lieu": "Centre fictif",
    "dateDebut": "2026-12-09",
    "dateFin": "2026-12-09",
    "objectifDons": null,
    "statut": "PLANIFIEE"
  }
}
~~~

Outbox (UUID, échecs, confirmation UTC) : `4e192170-d1c9-4413-b314-c88aefe2b5a7|0|2026-12-01 14:06:06.824874+00`. Deliver/ACK : 0/0 → 1/1.

~~~text
2026-12-01T15:06:06.981+01:00 publication confirmée 4e192170-d1c9-4413-b314-c88aefe2b5a7 medilink.event-volunteer.health-event.published.v1
2026-12-01T15:06:07.314+01:00 Imported message 4e192170-d1c9-4413-b314-c88aefe2b5a7 healthEventId=6 campaignId=1
~~~

### Port 9000 · événement 7

Corps de création et réponses obtenues, dans l’ordre création, publication et campagne.

~~~json
{
  "request": {
    "title": "Collecte fictive a2314e40",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:08",
    "endDate": "2026-12-09T18:06:08",
    "capacity": 24,
    "organizerId": 1001
  },
  "draft": {
    "id": 7,
    "title": "Collecte fictive a2314e40",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:08",
    "endDate": "2026-12-09T18:06:08",
    "capacity": 24,
    "status": "DRAFT",
    "organizerId": 1001
  },
  "published": {
    "id": 7,
    "title": "Collecte fictive a2314e40",
    "description": "Collecte universitaire fictive",
    "type": "BLOOD_DONATION",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:08",
    "endDate": "2026-12-09T18:06:08",
    "capacity": 24,
    "status": "PUBLISHED",
    "organizerId": 1001
  },
  "campaign": {
    "id": 2,
    "titre": "Collecte fictive a2314e40",
    "sourceEventId": 7,
    "description": "Collecte universitaire fictive",
    "type": "DON_DE_SANG",
    "lieu": "Centre fictif",
    "dateDebut": "2026-12-09",
    "dateFin": "2026-12-09",
    "objectifDons": null,
    "statut": "PLANIFIEE"
  }
}
~~~

Outbox (UUID, échecs, confirmation UTC) : `7e9cc1bb-a67d-4972-bf80-9143578618ca|0|2026-12-01 14:06:09.008877+00`. Deliver/ACK : 1/1 → 2/2.

~~~text
2026-12-01T15:06:09.015+01:00 publication confirmée 7e9cc1bb-a67d-4972-bf80-9143578618ca medilink.event-volunteer.health-event.published.v1
2026-12-01T15:06:09.020+01:00 Imported message 7e9cc1bb-a67d-4972-bf80-9143578618ca healthEventId=7 campaignId=2
~~~

### Vérification SQL indépendante

Extrait obtenu avec le shell JDBC H2, consommateur arrêté. Les deux premières
lignes de l’inbox correspondent aux deux campagnes. Une autre publication de la
source 6 et une publication AWARENESS ont aussi été traitées. La transaction
invalide a laissé zéro entrée pour son UUID.

~~~text
MESSAGE_ID                           | SOURCE_EVENT_ID
4e192170-d1c9-4413-b314-c88aefe2b5a7 | 6
7e9cc1bb-a67d-4972-bf80-9143578618ca | 7
91f3b7ed-1fd9-4dad-b816-89dca27cf8f0 | 6
02972329-aa6a-4806-88f9-4ce764c7c6c4 | 8
(4 rows, 7 ms)
ID | SOURCE_EVENT_ID | TITRE
1  | 6               | Collecte fictive c9f40d44
2  | 7               | Collecte fictive a2314e40
(2 rows, 0 ms)
ROLLBACK_COUNT
0
(1 row, 1 ms)
~~~

## Tests exécutés

| Suite | Résultat |
|---|---|
| Event · Maven Wrapper clean test puis clean package | 13/13 à chaque passage, aucun ignoré |
| Blood · Maven Wrapper clean test puis clean package | 9/9 à chaque passage, aucun ignoré |
| Newman Event sur 8087 | 52 requêtes, 75 assertions, zéro échec |
| Newman Event → Blood via 9000 | 3 requêtes, 4 assertions, zéro échec |
| Eureka, Config Server et Gateway | Modules empaquetés avec succès |
| Événement AWARENESS | Aucune campagne pour la source 8 |
| Redélivraison et nouvel UUID pour la même source | Une seule campagne pour la source 6 |
| JSON invalide, version 99, titre vide | Trois messages supplémentaires en DLQ, rollback inbox pour le titre vide |
| Panne du broker | Arrêt et relance du broker dédié dans le test Event, reprise de l’outbox vérifiée |
| Arrêt et redémarrage de Blood | Source 9, UUID eb41b166-d0ee-4bab-a206-5a1e994c7180 en attente avec zéro consommateur, campagne 33 après redémarrage. Les campagnes 1 et 2 étaient toujours accessibles. |

Docker Desktop ne répondait pas au premier passage. Après reprise du moteur,
les tests ont utilisé de vrais conteneurs. La version Testcontainers initialement
gérée par Boot 3.5.6 recevait une erreur Docker HTTP 400. Les dépendances de test
Blood utilisent désormais Testcontainers 2.0.5. Le starter AMQP utilise Spring
Rabbit 3.2.7 géré par Boot 3.5.6. Event conserve Boot 4.2.0 / Cloud 2026.0.0,
Blood et Gateway conservent Boot 3.5.6 / Cloud 2025.0.0. Le client Medical Record
existant reste en place. Son intégration avec un vrai Medical Record reste à tester.

## Gateway et services locaux

Les six collections `/api/events`, `/api/registrations`, `/api/missions`,
`/api/applications`, `/api/dons` et `/api/campagnes` ont donné HTTP 200 et
des JSON identiques en accès direct et via 9000. Les chemins Forum, Utilisateur
et Medical Record préexistants restent configurés. Les routes utilisent Eureka
et Spring Cloud LoadBalancer. La Gateway a retourné 503 avant l’inscription
d’Event. Un preflight Angular localhost:4200 a réussi, l’origine externe testée
a reçu 403. Les essais sur la console H2, Actuator env et les chemins génériques
préfixés par le nom de service ont donné 404. Le routage automatique par nom
est désactivé. Timeouts Gateway de connexion 2 s et de réponse 5 s. Les logs de
RoutePredicateHandlerMapping permettent de retrouver la route choisie.

- [Gateway · événements](http://localhost:9000/api/events) et [campagnes](http://localhost:9000/api/campagnes)
- [Swagger Event](http://localhost:8087/swagger-ui/index.html) et [Swagger Blood](http://localhost:8085/swagger-ui/index.html)
- [Eureka](http://localhost:8761), [Config Server](http://localhost:8888/blood-donation-service/default) et [RabbitMQ Management](http://localhost:15672)

### Contrôle final avec Eureka commun

Le serveur Eureka démarré initialement depuis IntelliJ a été remplacé sur 8761 par
le JAR du module commun. Le registre a affiché exactement une instance UP de
Blood (8085), Event (8087), Gateway (9000) et User Mock (8091).
La collection interservices a ensuite repassé via 9000 avec 4 requêtes
et 5 assertions réussies. Le nombre de lectures de campagne dépend du délai
de livraison asynchrone.

## Démarrage depuis la racine du worktree commun

Java 17, Python 3.9+, Docker Desktop et les wrappers Maven sont nécessaires.
Renseigner un fichier local à partir de `docker/.env.example` avec les
identifiants des volumes existants. Le lanceur accepte aussi le chemin du
fichier local du worktree Event. Il charge les identifiants en mémoire.
Il réutilise les services disponibles et prépare la base PostgreSQL de démonstration
si absente. Les journaux sont sous `<module>/target/integration.log`.

~~~powershell
foreach ($module in 'eureka-server','config-server','event-volunteer-service','blood-donation-service','api-gateway') {
    Push-Location $module
    try {
        .\mvnw.cmd clean package
        if ($LASTEXITCODE) { throw "Échec Maven pour $module" }
    } finally { Pop-Location }
}
.\start-demo.cmd --env-file ..\MediLink\docker\.env
npx --yes newman@6.2.3 run event-volunteer-service/docs/postman/MediLink.postman_collection.json -e event-volunteer-service/docs/postman/MediLink.local.postman_environment.json
npx --yes newman@6.2.3 run docs/Event-Blood.postman_collection.json --delay-request 550
~~~

Pour une autre installation, utiliser `docker/.env` de ce worktree ou donner
son chemin avec `--env-file`. L’ordre est PostgreSQL/RabbitMQ, Eureka, Config,
mock Utilisateur, Blood, Event puis Gateway. Le profil d’intégration Event
laisse son consommateur de démonstration désactivé. Le port du Forum annoncé
sur sa branche est 8084. L’audit local ne trouvait aucune instance sur 8085 ou
8086 à arrêter. La base PostgreSQL de développement et les volumes existants
ont été préservés.

## Branches et fichiers

La base Blood distante a été vérifiée sur `2503670` et Event sur `fb8d9d1`.
Le worktree Blood utilise `integration/blood-donation-rabbitmq`. La branche
commune conserve le serveur Eureka, le Config Server et la Gateway du collègue
et le Compose PostgreSQL/RabbitMQ de la branche Event. Le conflit du POM Eureka
a été résolu en gardant le module Eureka complet du collègue.

- Event (`7535a64`) : port, environnement Postman, README, contrat, DomainEvent,
  EventOutbox et test de publication.
- Blood (`0de1d57`) : POM, README, modèle et repository CampagneSante, schéma inbox,
  propriétés, RabbitMQConfig, HealthEventConsumer, DTO JSON, CampaignImportTest
  et BloodBrokerTest.
- Infrastructure commune : routes WebFlux, exposition Actuator via Config Server,
  lanceur Windows et Python, README, collection interservices, rapport et deux
  descriptions de PR. Les instantanés complets des fichiers sont disponibles
  avec `git show --stat 7535a64` et `git show --stat 0de1d57`.

## Publication à autoriser ultérieurement

Commandes préparées depuis la racine commune. Les deux fichiers de description
sont prêts à être utilisés pour la revue Blood puis pour la revue collective.

~~~powershell
git push origin feature/event-volunteer
git push origin integration/blood-donation-rabbitmq
gh pr create --draft --base feature/blood-donation-service --head integration/blood-donation-rabbitmq --title "Importer les collectes Event via RabbitMQ" --body-file docs/PR_BLOOD_RABBITMQ.md
git push origin integration/medilink-event-blood-gateway
gh pr create --draft --base main --head integration/medilink-event-blood-gateway --title "Intégrer Event, Blood et la Gateway commune" --body-file docs/PR_INTEGRATION.md
~~~
