# Présenter MediLink en cinq minutes

## A · Démarrer

Ouvrir `C:\Users\user\Desktop\AWD\MediLink-integration` dans VS Code. Depuis ce dossier, avec Docker Desktop démarré, Java 17 et Python 3.9+ :

~~~powershell
.\start-demo.cmd --env-file ..\MediLink\docker\.env
docker ps --format '{{.Names}} {{.Ports}}'
(Invoke-RestMethod http://localhost:9000/actuator/health).status
(Invoke-RestMethod http://localhost:8761/eureka/apps/USER-SERVICE -Headers @{Accept='application/json'}).application.instance | Select-Object instanceId,status,port
~~~

Les JAR sont déjà construits. Pour une reconstruction à froid, avant le lancement :

~~~powershell
foreach ($module in 'eureka-server','config-server','user-service','blood-donation-service','event-volunteer-service','api-gateway') {
    Push-Location $module
    try { .\mvnw.cmd clean package; if ($LASTEXITCODE) { throw "Échec de compilation pour $module" } }
    finally { Pop-Location }
}
~~~

Le lanceur lit `POSTGRES_PASSWORD`, `RABBITMQ_USER` et `RABBITMQ_PASSWORD` dans le fichier indiqué. Il génère au premier démarrage `docker/.env.user-demo` pour le volume MySQL. Conserver ce fichier local avec le volume. Ordre de lancement : MySQL 3307, PostgreSQL 5433 et RabbitMQ 5672/15672, Eureka 8761, Config 8888, User 8081, Blood 8085, Event 8087, Gateway 9000. Forum réserve 8084. Eureka doit montrer une seule instance User UP sur 8081.

## B · Montrer l’attente de la réponse HTTP

Importer dans Postman `docs/Event-User-Blood.postman_collection.json` et `docs/Event-User-Blood.local.postman_environment.json`. Sélectionner cet environnement. Dans le Runner, exécuter la collection dans l’ordre avec un délai de 550 ms. Elle crée son profil et calcule ses dates. Équivalent en ligne de commande :

~~~powershell
npx.cmd --yes newman@6.2.3 run docs/Event-User-Blood.postman_collection.json -e docs/Event-User-Blood.local.postman_environment.json --delay-request 550
~~~

Pour une présentation manuelle sur cette machine, ouvrir deux terminaux **avant** d’envoyer les requêtes :

~~~powershell
Get-Content .\event-volunteer-service\target\integration.log -Tail 8 -Wait | Select-String 'UserClient|publication confirmée'
~~~

~~~powershell
Get-Content .\user-service\target\integration.log -Tail 8 -Wait | Select-String 'DemoLookupLog'
~~~

1. Envoyer `GET http://localhost:9000/api/users/1`. Le profil fictif est `ACTIVE`. Le même GET direct fonctionne sur 8081.
2. Envoyer `POST http://localhost:9000/api/events` avec **Body → raw → JSON**. Exemple valable pour la présentation du 8 décembre 2026. Pour une date ultérieure, utiliser le Runner ou choisir deux dates futures.

~~~json
{
  "title": "Collecte de démonstration",
  "type": "BLOOD_DONATION",
  "city": "Tunis",
  "location": "Centre fictif",
  "startDate": "2026-12-15T10:00:00",
  "endDate": "2026-12-15T12:00:00",
  "capacity": 12,
  "organizerId": 1
}
~~~

3. Lire dans Event le GET Feign, le statut 200 et le JSON. Dans User, retrouver le même identifiant de corrélation. Le client reçoit ensuite **201**, `status=DRAFT`, `organizerId=1`. Copier le nouvel `id` dans la variable Postman `source`.
4. Rejouer le POST avec `organizerId: 4`. User renvoie le profil en 200 avec `INACTIVE` et Event répond **409 USER_INACTIVE**. Avec `9007199254740991`, les deux services renvoient **404**.

Pour retrouver les traces enregistrées lors de la validation :

~~~powershell
Select-String '2eb22c58-8bcd-4077-9757-77d48d4c86d2' .\event-volunteer-service\target\integration.log,.\user-service\target\integration.log
Select-String '/api/users/1\b' .\event-volunteer-service\target\integration.log -Context 0,2
Invoke-RestMethod http://localhost:9000/api/users/1 | ConvertTo-Json
~~~

## C · Suivre la publication jusqu’à Blood

Envoyer `PATCH http://localhost:9000/api/events/{{source}}/status?status=PUBLISHED` sans corps. La réponse est **200 PUBLISHED**. Envoyer ensuite `GET http://localhost:9000/api/campagnes` et rechercher le même `sourceEventId`. La campagne peut arriver après la réponse au PATCH.

Preuve déjà disponible pour la collecte **17**, la campagne **38** et le message **20c1f867-e180-4985-87f2-50ed13b4832b** :

~~~powershell
$source = 17
docker exec medilink-event-postgres psql -U healthevent -d healthevent_demo -x -c "SELECT id,attempts,published_at,payload FROM event_outbox WHERE payload::jsonb->>'healthEventId'='$source' AND payload::jsonb->>'eventType'='HealthEventPublished'"
Select-String '20c1f867-e180-4985-87f2-50ed13b4832b' .\event-volunteer-service\target\integration.log,.\blood-donation-service\target\integration.log
Invoke-RestMethod http://localhost:9000/api/campagnes/38 | ConvertTo-Json
docker exec medilink-event-rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers
~~~

Dans [RabbitMQ Management](http://localhost:15672/#/queues/%2F/medilink.professor.demo), se connecter avec les identifiants locaux. Dans **Get messages**, choisir **Nack message requeue true** et un nombre suffisant pour atteindre le nouveau message. Cliquer sur **Get Message(s)**. Comparer `eventId` et `healthEventId` avec l’outbox. Ce mode remet les livraisons en file.

## D · Expliquer à l’oral

~~~mermaid
sequenceDiagram
    participant G as Gateway
    participant E as Event
    participant U as User / MySQL
    participant P as PostgreSQL
    participant R as RabbitMQ
    participant B as Blood / H2
    G->>E: Créer une collecte
    E->>U: GET du profil via OpenFeign
    U-->>E: 200 et profil ACTIVE
    E->>P: Enregistrer le brouillon
    E-->>G: 201 DRAFT
    G->>E: Publier
    E->>P: Statut et outbox dans la même transaction
    E-->>G: 200 PUBLISHED
    E->>R: Le relais publie le message de l’outbox
    R-->>E: Confirmation de publication
    R->>B: Livraison
    B->>B: Enregistrer inbox et campagne
    B-->>R: Acquittement
~~~

« La Gateway reçoit les requêtes et Eureka indique où joindre chaque service. Pour créer la collecte, Event appelle User avec OpenFeign et attend son verdict. Un organisateur inactif arrête la création. À la publication, Event enregistre le changement de statut et le message dans son outbox. Le relais peut ainsi reprendre un envoi interrompu. RabbitMQ livre le message à Blood, qui crée la campagne et mémorise l’UUID dans son inbox avant d’acquitter. Si RabbitMQ livre deux fois, l’inbox et l’unicité de la source évitent une deuxième campagne. »
