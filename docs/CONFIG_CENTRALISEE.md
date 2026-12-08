# Configuration centralisée (Config Server, port 8888)

Toute la configuration des microservices Spring est dans **`config-server/src/main/resources/config/`**.
Chaque service ne garde localement que son nom et l'adresse du Config Server :

```yaml
spring:
  application:
    name: forum-service
  config:
    import: ${CONFIG_IMPORT:configserver:http://localhost:8888}
```

| Microservice | Fichier central | Consulter |
|---|---|---|
| user-service | `user-service.properties` | http://localhost:8888/user-service/default |
| blood-donation-service | `blood-donation-service.yml` | http://localhost:8888/blood-donation-service/default |
| event-volunteer-service | `event-volunteer-service.properties` (+ `-user-demo`) | http://localhost:8888/event-volunteer-service/default |
| forum-service | `forum-service.yml` | http://localhost:8888/forum-service/default |
| api-gateway | `api-gateway.yml` (routes, CORS) | http://localhost:8888/api-gateway/default |

Format YAML lisible : `http://localhost:8888/<service>-default.yml`. Profil : `http://localhost:8888/<service>/<profil>`.

Restent locaux : **eureka-server** (il démarre avant tout le monde) et **config-server** (il se configure lui-même).
Le service RDV (Node.js) n'utilise pas Spring Cloud Config.

## Règles

- **Aucun secret** dans ces fichiers : `${USER_DB_PASSWORD}`, `${POSTGRES_PASSWORD}`, `${RABBITMQ_PASSWORD}`… sont
  transmis tels quels par le Config Server et résolus par chaque service avec ses variables d'environnement.
- Démarrer le Config Server **avant** les services (`start-demo.cmd` le fait) : l'import est obligatoire.
- Après modification d'un fichier : reconstruire `config-server`, le redémarrer, puis redémarrer le service concerné.
- Tests : chaque service a sa copie dans `src/test/resources` avec `spring.cloud.config.enabled=false`.
