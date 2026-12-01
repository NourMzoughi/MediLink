# MediLink · Rapport de validation des étapes 7 à 9

Validation effectuée le **30 novembre 2026** (Africa/Tunis) sur Windows 11, Java 17.0.18, Maven Wrapper 3.10.2 et Docker Compose 5.2.0.

## 1. Résumé

Swagger/OpenAPI expose les 22 opérations des quatre contrôleurs. L’API renvoie des erreurs JSON communes. OpenFeign vérifie l’utilisateur pour les créations qui dépendent du service Utilisateur. Les sept transitions métier alimentent une outbox PostgreSQL. Le profil de démonstration consomme et déduplique les messages RabbitMQ.

## 2. Fichiers créés

Les chemins Java ci-dessous sont relatifs à `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/`.

| Périmètre | Fichiers |
|---|---|
| Documentation | `README.md`, `docs/TEST_REPORT.md` |
| Postman et mock | `docs/postman/MediLink.postman_collection.json`, `docs/postman/MediLink.local.postman_environment.json`, `docs/user_service_mock.py` |
| Configuration | `config/OpenApiConfig.java`, `config/RabbitConfig.java` |
| Erreurs | `exception/ApiError.java`, `exception/ApiExceptionHandler.java`, `exception/UserDirectoryException.java` |
| Feign | `client/UserClient.java`, `client/UserSummary.java`, `client/UserDirectory.java` |
| Verrous | `service/MissionLocks.java` |
| Outbox et consommateur | `messaging/event/DomainEvent.java`, `messaging/event/DomainEventType.java`, `messaging/producer/EventOutbox.java`, `messaging/producer/OutboxRelay.java`, `messaging/consumer/DemoEventConsumer.java` |
| Schéma et tests HTTP isolés | `src/main/resources/schema.sql`, `src/test/java/com/medilink/eventvolunteer/ApiErrorsTest.java` |
| Eureka | `../eureka-server/pom.xml`, `../eureka-server/src/main/java/com/medilink/discovery/EurekaServerApplication.java`, `../eureka-server/src/main/resources/application.properties` |
| Variables Docker | `../docker/.env.example` |

## 3. Fichiers modifiés

- Les quatre contrôleurs, les huit DTO, les quatre services et `VolunteerMissionRepository.java`.
- `pom.xml`, `EventVolunteerServiceApplication.java`, `src/main/resources/application.properties` et `EventVolunteerServiceApplicationTests.java`.
- `../docker/docker-compose.yml` et le fichier local ignoré `../docker/.env` pour les identifiants RabbitMQ de démonstration.

## 4. Dépendances ajoutées

| Dépendance | Version |
|---|---|
| `springdoc-openapi-starter-webmvc-ui` | 3.2.1 |
| `spring-cloud-starter-loadbalancer` | 5.1.0, BOM Spring Cloud 2026.0.0 |
| `spring-cloud-starter-netflix-eureka-server` | 5.1.0, BOM Spring Cloud 2026.0.0 |
| `spring-boot-starter-rabbitmq` et Spring AMQP | 4.2.0, Spring Boot 4.2.0 |
| Testcontainers JUnit Jupiter, PostgreSQL et RabbitMQ | 2.0.5, scope test |

Le starter OpenFeign existait déjà, en version 5.1.0 via le BOM. Springdoc 3.2.1 correspond à Spring Boot 4.2.x. [Matrice springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot) · [Spring Cloud 2026.0.0](https://spring.io/blog/2026/11/20/spring-cloud-2026-0-0-has-been-released/)

## 5. Commandes exécutées

~~~powershell
.\mvnw.cmd -B -DskipTests compile
.\mvnw.cmd clean test
.\mvnw.cmd clean package
.\mvnw.cmd -B -f ../eureka-server/pom.xml package
docker compose --env-file ../docker/.env -f ../docker/docker-compose.yml up -d --wait rabbitmq
docker compose --env-file ../docker/.env -f ../docker/docker-compose.yml up -d --wait postgres
docker exec medilink-event-postgres createdb -U healthevent healthevent_demo
docker exec medilink-event-postgres pg_isready -U healthevent -d healthevent_db
docker exec medilink-event-postgres pg_isready -U healthevent -d healthevent_demo
python docs/user_service_mock.py
npx --yes newman@6.2.3 run docs/postman/MediLink.postman_collection.json -e docs/postman/MediLink.local.postman_environment.json
git diff --check
git diff --cached --check
git status -sb
~~~

Les deux applications Java ont été lancées avec leur JAR. Event & Volunteer a utilisé le profil `messaging-demo` et l’URL JDBC de `healthevent_demo`. Des sondes HTTP, les API Eureka et RabbitMQ Management et des requêtes PostgreSQL en lecture ont complété les tests.

## 6. Résultats Maven

| Exécution | Résultat |
|---|---|
| Event & Volunteer `clean test` | BUILD SUCCESS · 13 tests, 0 échec, 0 erreur, 0 ignoré |
| Event & Volunteer `clean package` | BUILD SUCCESS · 13 tests, 0 échec, 0 erreur, 0 ignoré |
| Eureka `package` | BUILD SUCCESS · JAR démarré et inscriptions Eureka vérifiées |

## 7. Résultats des tests

| Test exécuté | Résultat observé |
|---|---|
| JUnit, MockMvc et Mockito isolés | 4 tests réussis. Bean Validation, JSON malformé, paramètre invalide, mappage des SQLSTATE 23505/23503 et masquage d’une erreur interne. |
| JUnit, MockMvc et Testcontainers | 9 tests réussis avec PostgreSQL 17 et RabbitMQ. |
| Concurrence | Une confirmation et une acceptation gagnent chacune la dernière place. La réduction de capacité concurrente et la prise de place aboutissent à un succès et un 409 sur chaque ressource. Deux opérations en attente du verrou parent voient l’événement annulé et sont refusées. |
| Newman 6.2.3 | 1 itération, 52 requêtes et 75 assertions, 0 échec. Les 22 opérations REST sont appelées. |
| Règles métier via Newman | Brouillon, publication, annulation, CRUD, dates invalides, suppressions protégées, doublons, réactivations et capacités vérifiés avec des données fictives. |

Les tests Testcontainers utilisent leurs propres conteneurs. Newman utilise `healthevent_demo`, distincte de `healthevent_db`.

## 8. Services et URLs vérifiés

| Adresse | Observation |
|---|---|
| <http://localhost:8085/api/events> | HTTP 200 |
| <http://localhost:8085/api/registrations> | HTTP 200 |
| <http://localhost:8085/api/missions> | HTTP 200 |
| <http://localhost:8085/api/applications> | HTTP 200 |
| <http://localhost:8085/swagger-ui/index.html> | HTTP 200 |
| <http://localhost:8085/v3/api-docs> | HTTP 200, 22 opérations |
| <http://localhost:8085/actuator/health> | HTTP 200, UP |
| <http://localhost:8761> | HTTP 200. Registre JSON avec `EVENT-VOLUNTEER-SERVICE` et `USER-SERVICE` en UP. |
| <http://localhost:15672> | HTTP 200. L’API Management authentifiée signale RabbitMQ 4.2.9, deux queues durables et un consommateur sur la queue de démonstration. |

PostgreSQL 17.12 accepte des connexions aux deux bases sur 5433. Le conteneur PostgreSQL a été recréé pour restreindre son port à l’interface locale, en réutilisant le volume `docker_event_postgres_data`.

## 9. Preuves synchrones

Lors de l’exécution Newman, la création pour l’organisateur fictif 1001 a renvoyé 201. Le journal du mock confirme les appels réels `GET /api/users/{id}`. Le mock a renvoyé 404 pour 1234567 et Event & Volunteer a renvoyé `404 USER_NOT_FOUND`. Le mock a renvoyé 200 avec `active=false` pour 1099 et Event & Volunteer a renvoyé `409 USER_INACTIVE`. Le registre Eureka contenait les deux services pendant l’exécution.

La suite automatisée vérifie aussi le JSON illisible, la propriété active manquante et l’identifiant incohérent (502), l’indisponibilité (503) et un timeout de lecture réel (504). Les trois écritures consultent le service Utilisateur. Les échecs contrôlés n’ont pas créé d’événement.

## 10. Preuves asynchrones

Après Newman, `healthevent_demo` contenait neuf lignes d’outbox confirmées et neuf UUID correspondants dans l’inbox, avec les sept types métier distincts. Exemple de réconciliation PostgreSQL avec les heures en UTC.

~~~text
3695bbca-cda5-40e9-bc5f-831c685180ef  HealthEventPublished
published_at 2026-11-30 21:38:58.033626+00
received_at  2026-11-30 21:38:58.055486+00
~~~

Extrait des journaux Testcontainers de `clean package`.

~~~text
RabbitMQ publication confirmée d183e457-035f-49fe-8d7e-2aa51347ccf8 medilink.event-volunteer.health-event.published.v1
RabbitMQ événement reçu d183e457-035f-49fe-8d7e-2aa51347ccf8 HealthEventPublished
RabbitMQ doublon ignoré d183e457-035f-49fe-8d7e-2aa51347ccf8
Outbox 2673159f-2bec-42f9-bb2c-aad979476e20 publication échouée tentative 1/10 (AmqpIOException)
RabbitMQ publication confirmée 2673159f-2bec-42f9-bb2c-aad979476e20 medilink.event-volunteer.health-event.published.v1
RabbitMQ événement reçu 2673159f-2bec-42f9-bb2c-aad979476e20 HealthEventPublished
~~~

Les tests ont vérifié le format JSON et la consommation des sept types. Un rollback a laissé l’événement en DRAFT, sans ligne d’outbox ni entrée dans l’inbox. L’arrêt puis la relance du broker ont démontré la reprise. Un JSON invalide a provoqué trois exécutions du consommateur, puis une livraison en DLQ avec l’en-tête `x-death`.

Les preuves brutes de la suite se régénèrent sous `target/surefire-reports/` avec Maven.

## 11. Problèmes rencontrés et corrections

- Le starter AMQP générique de Boot 4.2 ne fournit pas les classes RabbitMQ AMQP 0-9-1 de `RabbitTemplate`. Le starter RabbitMQ dédié compile et passe les tests.
- Un statut de requête inconnu produisait un 500. `TypeMismatchException` est maintenant traduit en 400 et couvert par MockMvc.
- Lors du premier passage, les conteneurs se sont arrêtés avant le contexte Spring. La fermeture du contexte à la fin de la classe a corrigé cet ordre et un arrêt propre a été observé.
- Les candidatures verrouillaient seulement la mission. Le verrou du parent est désormais acquis en premier, y compris pour les modifications et suppressions de mission.

## 12. Éléments non testés et périmètre

Le vrai contrat Utilisateur reste à confirmer avec l’équipe responsable. La démonstration Eureka utilise le mock isolé. Le consommateur de démonstration journalise les messages. Le raccordement à Notification et la reprise après crash entre ACK du broker et commit du relais restent à tester. Le test de doublon couvre l’effet attendu d’une livraison répétée.

## 13. État Git et données locales

Branche `feature/event-volunteer`, HEAD `daa86e6`, changements locaux. Les 28 entrées ajoutées à l’index avant la mission ont conservé leur état dans l’index. `git diff --check` et `git diff --cached --check` ont réussi. Aucun commit, push ni merge n’a été effectué. `docker/.env` est ignoré et les deux valeurs locales de mot de passe sont absentes des fichiers suivis ou destinés à être suivis.

## 14. Démonstration devant le professeur

Suivre le [démarrage local du README](../README.md#démarrage-local-et-démonstration). Afficher les deux instances dans Eureka. Dans Swagger ou Newman, créer et publier un événement fictif, puis montrer une confirmation et un refus de doublon. Afficher dans RabbitMQ Management la queue durable et son consommateur. Dans le terminal Event & Volunteer, retrouver le même UUID dans les lignes de publication et de réception.

Pour montrer la résistance à la concurrence, relancer `serializesTheLastRegistrationAndVolunteerPlaces` ou l’ensemble des tests Maven avec Docker disponible.

## 15. Prochaines étapes

Valider le contrat Utilisateur, sa règle de statut et ses éventuels rôles. Raccorder un consommateur Notification et décider des règles de rétention et de supervision de l’outbox. Intégrer ensuite Gateway et Keycloak conformément au découpage du projet.

## Vérification locale du consommateur sur 8086

Le 30 novembre 2026 à 23 h 14 (Africa/Tunis), le processus IntelliJ sur 8085 était connecté au broker avec les identifiants de Docker Compose. Le profil `messaging-demo` était absent de sa configuration effective. RabbitMQ comptait zéro consommateur pour la queue durable. Une seconde instance a démarré sur 8086 avec le profil `messaging-demo` et la base `healthevent_demo`. RabbitMQ Management a ensuite affiché un consommateur pour `medilink.event-volunteer.demo.v1` avec `ack_required=true`.

`POST /api/events` a créé l’événement fictif 4 en DRAFT (HTTP 201). `PATCH /api/events/4/status?status=PUBLISHED` l’a publié (HTTP 200).

~~~text
2026-11-30T23:14:42.875+01:00 RabbitMQ publication confirmée 936d344a-26b7-40bd-9858-9f9342a35027 medilink.event-volunteer.health-event.published.v1
2026-11-30T23:14:42.889+01:00 RabbitMQ événement reçu 936d344a-26b7-40bd-9858-9f9342a35027 HealthEventPublished
~~~

Sur le canal de ce consommateur, les compteurs `deliver` et `ack` sont passés chacun de 0 à 1 pendant l’opération. La queue a ensuite affiché zéro message prêt et zéro message sans acquittement. Dans PostgreSQL, le même UUID avait `event_outbox.published_at = 22:14:42.864606 UTC`, `event_demo_inbox.received_at = 22:14:42.887747 UTC` et zéro échec de publication.

La commande de redémarrage est dans le [README](../README.md#redémarrer-le-consommateur-de-démonstration). Le journal de l’instance vérifiée est disponible localement dans `target/messaging-demo-8086.log`.
