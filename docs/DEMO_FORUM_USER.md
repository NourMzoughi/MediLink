# Démontrer Forum, User et Event dans MediLink

## Préparer le poste

Depuis la racine, dans PowerShell, sur un poste de démonstration dédié avec Java 17, Python 3, Node/npm et Docker Compose v2. Utiliser des identités fictives. Si un autre projet occupe un port, lancer cette procédure dans une VM dédiée. Le lanceur peut réutiliser des services déjà accessibles aux ports standard.

```powershell
$ports = 8761,8888,9000,8081,8084,8085,8087,8090,5433,3307,3308,5672,15672,4200
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in $ports | Select LocalPort,OwningProcess
docker info --format '{{.ServerVersion}}'
foreach ($m in 'eureka-server','config-server','api-gateway','user-service','event-volunteer-service','blood-donation-service','forum-service') {
  Push-Location $m
  try { .\mvnw.cmd package; if ($LASTEXITCODE) { throw "Build $m" } } finally { Pop-Location }
}
foreach ($m in 'appointment-service','frontend') {
  Push-Location $m
  try {
    npm.cmd ci
    if ($LASTEXITCODE) { throw "npm ci $m" }
    npm.cmd run build
    if ($LASTEXITCODE) { throw "Build $m" }
  } finally { Pop-Location }
}
if (!(Test-Path docker/.env)) {
  python -c "import secrets,pathlib; pathlib.Path('docker/.env').open('x').write('POSTGRES_PASSWORD='+secrets.token_hex(32)+'\nRABBITMQ_USER=demo\nRABBITMQ_PASSWORD='+secrets.token_hex(32)+'\n')"
}
.\start-demo.cmd
```

Conserver les fichiers locaux de mots de passe entre démarrages. Pour les volumes déjà initialisés, reprendre les identifiants associés. Le script prépare les deux bases PostgreSQL sur le serveur commun, les bases MySQL User et RDV et les processus applicatifs. Dans un second terminal, lancer Angular avec `npm.cmd --prefix frontend start`, puis ouvrir `http://localhost:4200/forum`.

| Composant | Adresse locale | Vérification |
|---|---|---|
| Eureka | http://localhost:8761 | Les cinq services métier et la Gateway sont UP |
| Config Server | http://localhost:8888/forum-service/integration | propertySources contient forum-service-integration.yml |
| Gateway | http://localhost:9000 | /api/users, /api/events, /api/campagnes, /api/appointments, /api/consultations, /api/availabilities, /api/forum/categories, /api/forum/posts |
| User | http://localhost:8081/swagger-ui/index.html | GET /api/users/{id} |
| Forum | http://localhost:8084/swagger-ui.html | Publications, catégories, commentaires, signalements et modération |
| Event | http://localhost:8087/swagger-ui/index.html | Événements et publications |
| Blood | http://localhost:8085/swagger-ui.html | Campagnes |
| RDV | http://localhost:8090/api-docs | Rendez-vous, consultations et disponibilités |
| RabbitMQ | http://localhost:15672 | AMQP 5672 |

## Montrer le contrôle des auteurs

Importer `docs/Forum-User.postman_collection.json` dans Postman et exécuter la collection. Elle récupère une catégorie, crée trois utilisateurs fictifs et tente les quatre publications. Newman peut l'exécuter avec `newman run docs/Forum-User.postman_collection.json`.

Exemple de requêtes équivalentes, avec identifiants issus de la réponse du serveur.

```powershell
$api = 'http://127.0.0.1:9000/api'
$key = 'ml-demo-' + [guid]::NewGuid()
$body = @{keycloakId=$key;firstName='Demo';lastName='Forum';email="$key@example.invalid";city='Tunis';role='VOLUNTEER';status='ACTIVE'} | ConvertTo-Json
$u = Invoke-RestMethod "$api/users" -Method Post -ContentType application/json -Body $body
$c = @(Invoke-RestMethod "$api/forum/categories")[0]
$post = @{categoryId=$c.id;authorId=$u.id;title='Discussion fictive';content='Publication de démonstration.'} | ConvertTo-Json
Invoke-RestMethod "$api/forum/posts" -Method Post -ContentType application/json -Body $post
Get-Content forum-service/target/integration.log | Select-String 'correlation=|projection id/role/status' | Select-Object -Last 15
Get-Content user-service/target/integration.log | Select-String 'DemoLookupLog' | Select-Object -Last 10
```

Pour chaque GET, comparer le UUID de la ligne sortante de Forum avec celui de User. ACTIVE donne 201. INACTIVE et SUSPENDED donnent 400. Un auteur absent donne 404 côté User puis 400 côté Forum. Un corps User invalide donne 502, une instance inaccessible donne 503, un délai de lecture dépassé donne 504. Pour le cas 503, arrêter uniquement le processus User dédié à cet essai, répéter le POST puis relancer `python docs/run-integration.py user-service` sur ce poste. Relire `GET /api/forum/posts?authorId=...` pour vérifier l'absence d'écriture.

## Suivre un message de bout en bout

1. Dans RabbitMQ Management, ouvrir le vhost `/`. Créer une queue d’observation avec un nom propre à la séance, par exemple `medilink.observation.forum.20261208`. Dans l'exchange topic `medilink.events`, la lier à la clé `medilink.event-volunteer.health-event.published.v1`. Vérifier les deux bindings métier vers `medilink.forum.health-events.v1` et `medilink.blood-donation.events.v1`.
2. Importer et exécuter `docs/Event-User-Blood.postman_collection.json` avec `docs/Event-User-Blood.local.postman_environment.json`. En CLI, utiliser `newman run docs/Event-User-Blood.postman_collection.json -e docs/Event-User-Blood.local.postman_environment.json --delay-request 250`. Les bodies JSON dans la collection utilisent l’organisateur créé pendant le run et des dates futures. Pour effectuer la même publication manuellement, utiliser les commandes ci-dessous.
3. Dans **Get messages** de la seule queue d’observation, choisir **Nack message requeue true**. Copier le JSON livré. Comparer son `eventId` avec la ligne de l’outbox et celle de l’inbox Forum. Relever le `post_id`, lire la discussion par la Gateway et rechercher la campagne par `sourceEventId`.
4. Pour rejouer sur le banc dédié, ouvrir la **queue Forum** et utiliser **Publish message** avec le corps identique et `content_type=application/json`. La rediffusion cible Forum seul. Le même UUID doit conserver le même post. Vérifier le log « doublon ignoré ». Un second test sur ce banc avec le corps `{"schemaVersion":99}` doit aboutir dans `medilink.forum.health-events.v1.dlq` avec `x-death.reason=rejected`.

```powershell
$event = @{title='Collecte fictive';type='BLOOD_DONATION';city='Tunis';startDate=(Get-Date).AddDays(7).ToString('yyyy-MM-ddTHH:mm:ss');endDate=(Get-Date).AddDays(8).ToString('yyyy-MM-ddTHH:mm:ss');capacity=10;organizerId=$u.id} | ConvertTo-Json
$e = Invoke-RestMethod "$api/events" -Method Post -ContentType application/json -Body $event
Invoke-RestMethod "$api/events/$($e.id)/status?status=PUBLISHED" -Method Patch
docker exec medilink-event-rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers
docker exec medilink-event-postgres psql -U healthevent -d healthevent_demo -c "select id,routing_key,published_at from event_outbox order by created_at desc limit 5;"
docker exec medilink-event-postgres psql -U healthevent -d forum_demo -c "select id,post_id,processed_at from forum_processed_message order by processed_at desc limit 5;"
Get-Content forum-service/target/integration.log | Select-String 'RabbitMQ|republié|doublon' | Select-Object -Last 15
Invoke-RestMethod "$api/campagnes" | ForEach-Object { $_ } | Where-Object sourceEventId -eq $e.id
```

Le titre de la discussion reprend celui de l’événement. Une collecte est classée dans « Don de sang » et l’auteur est son organisateur. Les anciennes enveloppes sans snapshot utilisent une lecture HTTP du détail avec repli vers une discussion générique.

## Si la démonstration s'interrompt

- **Gateway 503**. Vérifier la fiche d’instance dans Eureka, son port et le journal de démarrage dans `<module>/target/`. Attendre la mise à jour du registre.
- **Forum ne démarre pas**. Vérifier le JAR du Config Server, la présence de sa source de configuration, la base `forum_demo` et l’identifiant local de PostgreSQL.
- **La campagne apparaît seule**. Examiner les bindings, le nombre de consommateurs Forum et sa DLQ. Une publication antérieure à la déclaration de la queue ne peut pas être relue depuis cette queue. Déclarer l’observation avant la publication.
- **Les tests Testcontainers sont ignorés**. Vérifier `docker info` puis relancer les tests Maven Event et Blood sur un moteur Docker accessible.
- **La page Angular signale un échec**. Tester directement `http://localhost:9000/api/forum/posts` et vérifier l’origine Angular sur le port 4200. La page présente les discussions de la première page. Les opérations d’écriture de cette démonstration passent par Postman.
