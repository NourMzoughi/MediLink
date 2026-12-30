# MediLink — Rapport d’intégration pré-Keycloak

Date : 21 décembre 2026. Branche locale `integration/medilink-with-keycloak`, worktree `C:\Users\user\Desktop\AWD\MediLink-Keycloak`.

## 1. Audit Git

Le fetch de `origin` a confirmé les quatre têtes annoncées. Le worktree initial était propre, sur `port/event-user-openfeign` (f56e4c0). La branche et le dossier de destination étaient absents. La base retenue est 212f238. Aucun push effectué.

| Branche distante | Tête | Ancêtre commun avec la base |
|---|---|---|
| integration/medilink-with-forum | 212f238 | 212f238 |
| integration/medilink-with-rdv | 9f3102a | d8e3e27 |
| feature/blood-donation-service | c8521df | 0de1d57 |
| feature/forum-integration-aymen | 9decc9c | d8e3e27 |
| port/event-user-openfeign | f56e4c0 | 7535a64 |

La comparaison du service Event entre f56e4c0 et 212f238 est vide. La base contient déjà l'intégration b14d2fb, RDV d8e3e27, les apports de Forum et les services partagés. Le merge d4c4999 contient la première intégration Forum depuis la branche autonome. La comparaison 212f238..9decc9c montre 41 fichiers différents dont 23 dans forum-service, et des suppressions des tests User, profils et routes RDV/Forum de la base. Une intégration sélective a évité ces régressions.

| Commit source | Commit local | Résultat |
|---|---|---|
| 9f3102a | db1b9e0 | Angular événements, conservation de la route Forum |
| c8521df | 00eb64e | Validation synchrone du donneur via GET /api/users/{id} |
| f9604da | 86dad3d | Configurations autonomes Forum, documentation, tests JSON et snapshot |
| 2c3b05b | 9d46de6 | MEDILINK_GATEWAY_PORT dans le lanceur avec tous les contrôles RDV |
| 9decc9c | d5b612f | Config centralisée, paramètres Forum, tests |
| Corrections locales | df44851 | Activation réelle de la validation donneur en intégration, suppression du doublon de dépendance Config |
| Correction tests | 61769c9 | Isolation explicite des tests Forum du Config Server actif |

Les cherry-picks conservent les auteurs d'origine. Conflits RDV (app.routes.ts) résolus en conservant une route Events réelle et le chargement différé Forum. Conflits f9604da sur run-integration.py, UserSummary, FeignUserValidationService, HealthEventDiscussionService et FeignUserValidationServiceTest résolus avec le code de base déjà plus complet (contrat strict id/role/status, erreurs 502/503/504, déduplication transactionnelle par claim et snapshot avec repli Feign). L'acceptation d'un utilisateur sans statut aurait supprimé une validation existante. Les conflits 2c3b05b ont conservé les routes RDV, Blood et Forum dans les contrôles de disponibilité.

## 2. Contrats et fonctionnalités

- Angular Events appelle GET /api/events sur la Gateway et attend une liste. Les onze champs du modèle correspondent à HealthEventResponse (id, title, description, type, city, location, startDate, endDate, capacity, status, organizerId).
- Blood utilise UserSummary avec status ACTIVE, INACTIVE ou SUSPENDED, id, role et autres champs compatibles avec UserProfileResponse. Les propriétés JSON supplémentaires sont ignorées. Le démarrage autonome conserve USER_VALIDATION_ENABLED=false, le lanceur intégré l'active. Les consommateurs, import des campagnes, DLQ et déduplication ne figurent pas dans le diff.
- Forum conserve ForumUserIntegrationTest, DemoFeignConfig, validation User réelle et les profils integration/user-demo, les collections Postman, les guides, les composants Angular et la déduplication. L'endpoint GET /api/forum/settings indique la provenance de la configuration et les paramètres métier. La config centralisée est dans config-server/src/main/resources/config/forum-service.yml. Le profil integration existant reste actif.
- Les routes Gateway, les configurations Docker communes et RDV existantes sont conservées. Le compose autonome Forum utilise maintenant 5434/5673 pour éviter un conflit avec l'infrastructure commune. Angular utilise encore localhost:9000 dans ses services, donc utiliser ce port pour la démo complète ou prévoir une configuration d'URL frontend avant de choisir un autre port.

### Fichiers modifiés

La liste exhaustive se reproduit avec `git diff --name-status 212f238 HEAD`. Les changements concernent :
- blood-donation-service/README.md, client/UserClient.java, dto/UserSummary.java, service/DonService.java, service/{FeignUserValidationService,NoOpUserValidationService,UserValidationService}.java, application.yml, DonServiceTest.java et application-test.yml.
- config-server/src/main/resources/config/forum-service.yml.
- docs/FORUM_INTEGRATION.md, docs/run-integration.py et le présent rapport.
- forum-service/README.md, docker-compose.yml, pom.xml, controller/ForumSettingsController.java, integration/VolunteerDomainEvent.java, application.yml, ForumApiIntegrationTest.java, VolunteerDomainEventJsonTest.java, HealthEventDiscussionServiceTest.java et application-test.yml.
- frontend/src/app/app.routes.ts, components/events/events.component.ts, models/health-event.ts et services/event.service.ts.

## 3. Architecture et ports

| Composant | Technologie | Port | Persistance | Eureka / Config | API / Swagger |
|---|---|---:|---|---|---|
| eureka-server | Java 17, Boot 3.5.6 / Cloud 2025.0.0 | 8761 | aucune | serveur de registre | /eureka/apps |
| config-server | Java 17, Boot 3.5.6 / Cloud 2025.0.0 | 8888 | fichiers embarqués, profil native | serveur Config | /{application}/{profil} |
| config-repo | fichiers properties | — | Git/config | user-service.properties historique | — |
| api-gateway | Java 17, Boot 3.5.6 / Cloud 2025.0.0 WebFlux | 9000 | aucune | client Eureka/Config | routes lb:// |
| user-service | Java 17, Boot 4.2.0 / Cloud 2026.0.0 | 8081 | MySQL 3307 démo | client Eureka/Config | /api/users, patients, doctors, volunteers ; Swagger |
| event-volunteer-service | Java 17, Boot 4.2.0 / Cloud 2026.0.0 | 8087 | PostgreSQL 5433 | client Eureka ; **Config Client absent** | /api/events, registrations, missions, applications ; Swagger |
| blood-donation-service | Java 17, Boot 3.5.6 / Cloud 2025.0.0 | 8085 | H2 | client Eureka/Config | /api/dons, campagnes ; Swagger |
| appointment-service | Node/Express 4.21, TypeScript 5.7, Sequelize 6 | 8090 | MySQL 3308 démo | eureka-js-client ; config locale/env | appointments, consultations, availabilities ; /api-docs |
| forum-service | Java 17, Boot 3.5.6 / Cloud 2025.0.0 | 8084 | PostgreSQL 5433 intégré, 5434 autonome | client Eureka/Config | /api/forum/** ; /swagger-ui.html |
| medical-record-service | dossier .gitkeep | — | — | — | route Gateway déclarée, aucune instance |
| frontend | Angular 17 / TypeScript 5.2 | 4200 | aucune | client HTTP Gateway | RDV, dashboard, Events et Forum ; autres écrans placeholders |
| docker | Compose v2 | 5433, 3307, 3308, 5672, 15672 | PostgreSQL 17, MySQL 8, RabbitMQ 4.2 | infrastructure | console RabbitMQ 15672 |

Le Config Server lit les fichiers de config-server/src/main/resources/config avec le profil native. Le répertoire config-repo n'est pas le backend natif utilisé par ce lanceur. Event possède application.properties et un profil user-demo, mais aucune dépendance Spring Cloud Config ni import configserver. Pour une centralisation complète, préparer un fichier event-volunteer-service.yml et le client Config compatible avec Cloud 2026.0.x, tester le profil local et la priorité des variables d'environnement. Le service RDV utilise ses variables locales. Aucun starter Spring Security / OAuth2 Resource Server détecté dans les POM métier. User possède le champ keycloakId et des statuts dans son modèle ; aucun serveur Keycloak configuré.

### Communications

```text
Angular -> Gateway -> Eureka -> User / Event / Blood / Forum / RDV
Event -> User (OpenFeign, organisateur/volontaire)
Blood -> User (OpenFeign, donneur ACTIVE)
Forum -> User (OpenFeign, auteurs et signalements)
Forum -> Event (OpenFeign, repli si ancien message sans snapshot)
RDV -> User (Axios HTTP, patient/médecin)
Blood -> Medical-record (OpenFeign optionnel, validation désactivée)
Config Server -> Gateway / User / Blood / Forum
Event -> RabbitMQ medilink.events -> Blood (campagnes) + Forum (discussions)
Forum -> RabbitMQ medilink.events -> file notification
RDV -> RabbitMQ medical_events_exchange -> notifications et facturation/pharmacie
```

Les messages HealthEventPublished v1 incluent eventId, eventType, schemaVersion, healthEventId et snapshot healthEvent. Les consommateurs sont indépendants. Blood et Forum disposent de déduplication et retry/DLQ. Les événements RDV utilisent encore un contrat et un échange distincts. Notification, dossier médical et services de facturation ne disposent pas d'implémentation commune dans cette base.

## 4. Validation

Environnement utilisé : Java 17.0.18, Maven 3.9.14, Node 24.15.0, npm 11.12.1, Python 3.13.14, Docker Engine 29.6.1 et Newman 6.2.3. Docker Desktop était initialement arrêté, puis a été démarré pour exécuter les tests actifs. Les conteneurs PostgreSQL et RabbitMQ existants ont des noms fixes ; quatre nouveaux conteneurs de test préfixés medilink-pre-keycloak ont été créés avec des données fictives et des mots de passe générés hors dépôt. Les services applicatifs ont été lancés depuis les JAR compilés et le dist RDV. Les instances de test ont ensuite été arrêtées, sans supprimer les volumes ni intervenir sur les conteneurs des autres projets.

### Java

| Projet | clean test | clean package | Tests lors du package |
|---|---|---|---:|
| api-gateway | Réussi | Réussi | 1 |
| blood-donation-service | Réussi avec Docker, 14/14 après relance | Réussi avec Docker | 14 |
| config-server | Réussi | Réussi | 1 |
| eureka-server | Réussi | Réussi | 1 |
| event-volunteer-service | Réussi avec Testcontainers | Réussi | 13 |
| forum-service | Réussi | Réussi après correction | 34 |
| user-service | Réussi | Réussi | 1 |
| **Total package** | | **7/7** | **65, 0 échec, 0 erreur, 0 ignoré** |

Un premier package Forum a échoué car le Config Server démarré entre les deux exécutions fournissait une config distante au test censé être local. Les deux tests d'intégration ont reçu des propriétés explicites pour désactiver le client Config dès le démarrage (61769c9). Le nouveau clean test et le clean package ont passé les 34 tests avec Config Server actif. ForumUserIntegrationTest teste les réponses Feign contre un serveur HTTP simulé ; les tests de la section suivante utilisent le véritable User Service. Blood a initialement ignoré un test faute de Docker, puis les 14 tests ont réussi lors du package et du clean test relancé. La déduplication et la réception RabbitMQ de Blood et les tests Event Testcontainers ont été exécutés avec Docker actif.

### Node, Angular et Compose

| Commande | Résultat |
|---|---|
| npm ci, appointment-service | Réussi ; audit npm 8 vulnérabilités (2 critiques) |
| npm run build, appointment-service | Réussi (TypeScript) |
| npm test, appointment-service | Non applicable : script test absent |
| npm ci, frontend | Réussi ; audit npm 65 vulnérabilités (4 critiques, 21 élevées) |
| npm run build, frontend | Réussi ; avertissement budget CSS sidebar 3,03 kB pour 2 kB |
| npm test -- --watch=false --browsers=ChromeHeadless, frontend | Échoué TS18003, aucun fichier spec.ts dans le projet |
| docker compose config --quiet | Réussi pour docker/docker-compose.yml, docker/user-demo.yml, docker/rdv-demo.yml et forum-service/docker-compose.yml avec variables fictives |
| python -m py_compile docs/run-integration.py | Réussi |
| Rendu Angular Chromium headless | Réussi : /events, 4 articles et /forum, 5 articles réels, contrôles HTTP 200 et présence de Collecte fictive Newman |

Les vulnérabilités npm concernent les dépendances existantes des deux projets ; ne pas appliquer de mise à jour forcée sans vérifier les migrations de versions et les tests. Les tests Angular unitaires sont absents avant l'intégration ; le contrôle Chromium a effectivement chargé les deux routes et leurs données via le backend réel.

### Newman et scénarios HTTP

| Collection | Cible | Requêtes | Assertions | Verdict |
|---|---|---:|---:|---|
| Event-User-Blood | Gateway, services réels | 9 | 11/11 | Réussi |
| Forum-User | Gateway, services réels | 8 | 4/4 | Réussi |
| Event-Blood | Gateway, services réels | 4 | 5/5 | Réussi |
| MediLink (Event) | Gateway, services réels | 58 | 81/81 | Réussi |
| MediLink-BloodDonation | Blood intégré | 7 | aucune | Exécuté ; POST donneur 500 rejeté 400 par validation réelle (ID inexistant), sortie Newman 0 sans assertion |
| MediLink-Forum | Forum intégré | 34 | 28/35 | Échoué ; collection autonome utilise des IDs fixes, certains ne correspondent pas à des utilisateurs actifs |
| MediLink-BloodDonation | Blood autonome, nouvelle base H2, validation externe désactivée | 7 | aucune | Toutes requêtes HTTP 2xx, sortie Newman 0 |
| MediLink-Forum | Forum autonome, PostgreSQL de test distinct, validation externe désactivée | 34 | 35/35 | Réussi |

Les deux collections historiques autonomes ont donc été vérifiées dans leur environnement cible, en plus des scénarios interservices utilisant les vrais services et la validation User activée. Leur adaptation à des identifiants créés dynamiquement par User est recommandée pour un usage intégré. Les réponses 4xx attendues dans les tests de règles métier sont vérifiées par les assertions des collections.

| Scénario demandé | Résultat réel |
|---|---|
| 1. Event → User OpenFeign | Vérifié par Event-User-Blood et MediLink Event : utilisateur réel présent, absent et inactif, validations HTTP |
| 2. Blood → User OpenFeign | Vérifié par POST /api/campagnes/{id}/dons : ACTIVE 201 ; INACTIVE, SUSPENDED, absent 400 |
| 3. Forum → User OpenFeign | Vérifié par Forum-User : publication ACTIVE 201 ; INACTIVE, SUSPENDED, absent 400 |
| 4. Event → RabbitMQ → Blood | Vérifié : collecte publiée (événement 1), une campagne correspondante sourceEventId=1, PLANIFIEE |
| 5. Event → RabbitMQ → Forum | Vérifié : discussion contenant le titre de l'événement 1 dans /api/forum/posts |
| 6. Gateway | HTTP 200 sur /api/users, /api/events, /api/forum/categories, /api/forum/settings, /api/campagnes et /api/appointments |
| 7. Config Server | HTTP 200 /forum-service/default ; /api/forum/settings retourne configSource=config-server ; User chargé via config obligatoire ; Event non-client |
| 8. Eureka | Instances UP : API-GATEWAY, BLOOD-DONATION-SERVICE, CONFIG-SERVER, EVENT-VOLUNTEER-SERVICE, FORUM-SERVICE, RDV-CONSULTATION-SERVICE, USER-SERVICE |
| 9. Angular | Vérifié en Chromium headless sur les routes /events et /forum, présence de données de test affichées |

Les deux premières collections Event-Blood ont attendu la campagne et asserté son unicité. Les tests unitaires/avec broker couvrent également le traitement de doublons ; la republication manuelle d'un même message RabbitMQ dans la plate-forme entière n'a pas été exécutée, et les scénarios DLQ n'ont pas été injectés contre ce broker de démo. Les règles de retry/DLQ existantes ont été conservées.

Les journaux des commandes Maven sont dans le répertoire temporaire Windows sous medilink-pre-<service>-<goal>.log, les logs Newman et du runtime de validation sous medilink-pre-keycloak-runtime. Les fichiers temporaires de configuration ne font pas partie du dépôt.

**Verdict : la version commune est validée pour démarrer la séance 8 avec les services actuels.** Avant une publication commune, traiter les dépendances vulnérables et les lacunes listées, mettre en place des tests unitaires Angular, et adapter les collections historiques si elles doivent servir de tests intégrés. Le dossier médical reste à implémenter. La sécurité applicative est le travail de la séance 8.

## 5. Plan pour la séance 8 — proposition, sans installation

1. Valider le fonctionnement de référence de la section 4. Stabiliser les dépendances avant la sécurisation et planifier le passage des services Boot 3.5/Cloud 2025.0 vers une ligne compatible actuellement maintenue. Spring Cloud 2025.0 est compatible avec Boot 3.5, mais son support OSS s'est terminé le 30 juin 2026. Cloud 2026.0.1 cible Boot 4.2.1. Éviter de mélanger les versions de Spring Security imposées par les BOM. Sources : [Spring Cloud](https://spring.io/projects/spring-cloud/), [2025.0.3](https://spring.io/blog/2026/06/11/spring-cloud-2025-0-3-aka-northfields-has-been-released/), [2026.0.1](https://spring.io/blog/2026/12/18/spring-cloud-2026-0-1-has-been-released/).
2. Candidat au 21 décembre : Keycloak 26.8.3 (image officielle quay.io/keycloak/keycloak:26.8.3) et adaptateur JavaScript 26.2.5, à vérifier avec Angular 17. Voir [téléchargements Keycloak](https://www.keycloak.org/downloads). Épingler les versions après validation locale. Keycloak communique par OIDC standard, indépendamment de la version Boot. Créer un realm `medilink`, avec rôles PATIENT, DOCTOR, VOLUNTEER, ADMIN (UserRole), sans rôle métier supplémentaire présumé. Clients proposés : `medilink-angular` public (Authorization Code + PKCE S256), `medilink-api` audience, clients confidentiels par service pour les échanges techniques. Définir les redirect URIs localhost:4200 et les web origins exactes. Désactiver les flows inutiles ; secrets en environnement.
3. Lier le claim JWT `sub` stable au champ keycloakId unique du User Service ; conserver id numérique pour les entités métier existantes et les contrats de messages. Établir un processus de provisioning idempotent et une migration de profils fictifs avant les données réelles. Les profils patient, médecin et volontaire restent dans User Service ; le statut INACTIVE/SUSPENDED doit effectivement bloquer les actions et les sessions selon la politique choisie.
4. Configurer Gateway avec Resource Server réactif et les services Java comme Resource Server servlet. Valider signature, expiration, issuer, audience et mapper explicitement les rôles `realm_access.roles`. Sécuriser aussi RDV avec validation JWT/JWKS. Les routes d'infrastructure (Eureka, Config, Actuator, console RabbitMQ) restent internes au réseau. Documentation Swagger et health accessibles uniquement suivant la politique de dev. Références : [Spring Boot OAuth2](https://docs.spring.io/spring-boot/reference/security/oauth2.html), [Spring Security JWT](https://docs.spring.io/spring-security/reference/7.0/servlet/oauth2/resource-server/jwt.html).
5. Politique initiale à valider : public uniquement page de connexion et éventuellement consultation anonymisée des événements publiés, campagnes ouvertes, catégories/discussions Forum selon décision métier ; toutes mutations authentifiées. En déduire le userId depuis sub, interdire la substitution d'authorId/organizerId/donneurId. Patient gère ses RDV, docteur ses consultations/disponibilités, volontaire ses inscriptions, admin modération, catégories, gestion utilisateurs. Les opérations de dossier médical nécessiteront contrôle d'accès par patient et médecin autorisé. Les listes de profils sans filtre ne doivent pas être publiques.
6. Pour Feign : propager le Bearer utilisateur uniquement vers les services de confiance pour les requêtes déléguées ; employer client credentials et permissions minimales pour les travaux système tels que consommateurs/outbox. Ne pas inclure de tokens dans les messages RabbitMQ, journaux ou URL. Tester 401 token absent/expiré, 403 rôle incompatible, 200/201 cas autorisé et isolation entre utilisateurs.
7. Angular : adapter Keycloak JS ou un client OIDC compatible Angular 17, initialisation asynchrone, guards, interceptor HTTP limité à la Gateway, logout et renouvellement. Pas de secret client ni stockage persistant du token. [Adaptateur Keycloak JS](https://www.keycloak.org/securing-apps/javascript-adapter).
8. Compose : conteneur Keycloak distinct sur 127.0.0.1:8180 vers 8080, PostgreSQL dédié et réseau privé. Préparer export du realm sans secrets, healthcheck, volumes nommés et variables locales. Une vérification TCP du port 8180 n'a trouvé aucun listener le 21 décembre. En réseau Docker, prévoir un issuer stable joignable par navigateur et services, puis HTTPS et proxy adaptés hors dev.
9. Tester de nouveau les neuf scénarios d'intégration après chaque changement de sécurité. Ne publier qu'après validation de tous les builds et tests applicables, revue par les six contributeurs, audit des dépendances, validation d'absence de secrets dans le diff, contrôle des configurations et confirmation de stratégie de migration des profils. Aucun push pendant cette tâche.

## 6. Lancement Windows PowerShell

Depuis un poste de démo dédié et avec des ports libres. Le lanceur existant réutilise les services déjà accessibles ; identifier les processus avant tout lancement et employer des bases et volumes de test indépendants. Pour des volumes existants, conserver leurs mots de passe d'origine. Voir docs/DEMO_FORUM_USER.md.

```powershell
Set-Location C:\Users\user\Desktop\AWD\MediLink-Keycloak
git status --short --branch
docker info --format '{{.ServerVersion}}'
$ports=8761,8888,9000,8081,8084,8085,8087,8090,5433,3307,3308,5672,15672,4200,8180
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in $ports
foreach ($module in 'eureka-server','config-server','api-gateway','user-service','event-volunteer-service','blood-donation-service','forum-service') {
  mvn -B -f "$module/pom.xml" clean package
  if ($LASTEXITCODE) { throw "Build $module" }
}
foreach ($module in 'appointment-service','frontend') {
  Push-Location $module
  try { npm.cmd ci; if ($LASTEXITCODE) { throw 'npm ci' }; npm.cmd run build; if ($LASTEXITCODE) { throw 'Build' } }
  finally { Pop-Location }
}
# Sur une infrastructure neuve uniquement, générer les secrets locaux si absents.
if (!(Test-Path docker/.env)) {
  python -c "import secrets,pathlib; pathlib.Path('docker/.env').open('x').write('POSTGRES_PASSWORD='+secrets.token_hex(32)+'\nRABBITMQ_USER=demo\nRABBITMQ_PASSWORD='+secrets.token_hex(32)+'\n')"
}
$env:MEDILINK_GATEWAY_PORT='9000'
.\start-demo.cmd
# Dans un autre terminal :
npm.cmd --prefix frontend start
# http://localhost:4200/events et http://localhost:4200/forum
```

Les fichiers .env restent locaux et ignorés par Git. Pour éviter les conflits avec les conteneurs historiques à nom fixe, les tests de cette tâche emploient des conteneurs dédiés. Aucun volume existant ne doit être supprimé.