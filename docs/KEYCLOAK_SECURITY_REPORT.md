# MediLink — Sécurité 8.6 à 8.8

## Architecture

```mermaid
flowchart LR
    K[Keycloak 8180] -->|JWKS et JWT| G[Gateway 9000 — WebFlux]
    K -->|JWKS| E[Event 8087 — Servlet]
    K -->|JWKS| U[User 8081 — endpoints internes]
    A[Postman / futur Angular] -->|Bearer| G
    G -->|Bearer| E
    E -->|Feign avec Bearer| U
    E -->|Outbox et UUID| R[RabbitMQ]
    R --> B[Blood]
    R --> F[Forum]
    C[Config Server 8888] --> E
    C --> G
```

Versions d'origine conservées. Gateway Boot 3.5.6 / Cloud 2025.0.0 et Event/User Boot 4.2.0 / Cloud 2026.0.0, Java 17, Keycloak 26.8.4. Les starters Resource Server correspondants apportent Spring Security, JOSE et les décodeurs JWT. Spring Security Test est de portée test. Event reçoit aussi le starter Config.

Le JWT est vérifié par signature RSA/JWKS, issuer exact, audience medilink-api, expiration et not-before. Le convertisseur conserve les scopes et mappe les quatre rôles du realm vers ROLE_*. L'API est stateless, CSRF désactivé pour les Bearer tokens. Les erreurs de sécurité retournent 401/403 JSON (les refus CORS sont gérés par le filtre CORS). La Gateway accepte uniquement l'origine http://localhost:4200. Le Bearer reste dans les requêtes routées.

## Matrice Gateway et Event

A = ADMIN, P = PATIENT, V = VOLUNTEER, D = DOCTOR. Tout accès métier Event requiert un profil ACTIVE correspondant au sub et un rôle métier unique cohérent avec User. Les lectures propres sont filtrées et les accès unitaires étrangers refusés.

| Méthode | Chemin | Rôles | Contrôle Event |
|---|---|---|---|
| GET | /api/events | A P V D | A tous, autres PUBLISHED uniquement |
| GET | /api/events/{id} | A P V D | Même règle |
| POST | /api/events | A | Organisateur actif vérifié via User |
| PUT | /api/events/{id} | A | Règles métier conservées |
| PATCH | /api/events/{id}/status | A | Transitions métier |
| DELETE | /api/events/{id} | A | Dépendances métier |
| GET | /api/missions | A V | V uniquement événement publié |
| GET | /api/missions/{id} | A V | Même règle |
| POST | /api/missions | A | Validation métier |
| PUT | /api/missions/{id} | A | Validation métier |
| DELETE | /api/missions/{id} | A | Validation métier |
| GET | /api/registrations | A P V | Propriétaire ou A |
| GET | /api/registrations/{id} | A P V | Propriétaire ou A |
| POST | /api/registrations | A P V | ID propre ou mandat administratif |
| PATCH | /api/registrations/{id}/confirm | A | Capacité et statut |
| PATCH | /api/registrations/{id}/cancel | A P V | Propriétaire ou A |
| GET | /api/applications | A V | Propriétaire ou A |
| GET | /api/applications/{id} | A V | Propriétaire ou A |
| POST | /api/applications | A V | ID propre ou mandat administratif |
| PATCH | /api/applications/{id}/accept | A | Capacité et statut |
| PATCH | /api/applications/{id}/reject | A | Statut |
| PATCH | /api/applications/{id}/cancel | A V | Propriétaire ou A |
| Toute | /api/users/**, /api/patients/**, /api/doctors/**, /api/volunteers/** | A | Gateway uniquement |
| Toute | /api/dons/**, /api/campagnes/**, /api/forum/** | A | Gateway uniquement |
| Toute | /api/appointments/**, /api/consultations/**, /api/availabilities/**, /api/medical-records/** | A | Gateway uniquement |
| GET | /actuator/health | Public local | Gateway et Event |
| OPTIONS | /api/** | Origine Angular | Preflight Gateway |
| GET | /swagger-ui/** et /v3/api-docs/** | Public local | Event direct uniquement |

Les routes restantes sont refusées par défaut. Aucun routage vers les consoles ni les endpoints internes User. Les modules des collègues restent protégés — la Gateway avec une règle ADMIN provisoire, faute de contrôles d'appropriation dans leurs services. DOCTOR accède uniquement aux événements publiés.

## Identité et Feign

```mermaid
sequenceDiagram
    participant P as Client
    participant G as Gateway
    participant E as Event
    participant U as User
    P->>G: JWT + userId
    G->>E: JWT
    E->>U: GET /internal/users/me + JWT
    U-->>E: sub associé, id métier, rôle, statut
    E->>E: @PreAuthorize, vérification id et rôle
    E->>U: GET /internal/users/{id} + JWT
    U-->>E: id et statut cible
    E-->>P: Résultat métier
```

Les deux nouveaux endpoints User valident eux-mêmes le JWT. /me résout exclusivement UserProfile.keycloakId — partir du sub. Le lookup cible est limité au profil propre ou — un ADMIN actif. Les anciens endpoints User sont conservés pour Blood, Forum et RDV. Les données numériques existantes, le schéma métier et l'outbox restent identiques. Aucun lien automatique par nom ou email. Les contrôleurs Event utilisent @PreAuthorize pour les opérations et @PostAuthorize/@PostFilter pour les lectures. Le contexte de profil est limité — la requête. Les annulations vérifient le propriétaire avant l'écriture. Les services vérifient ensuite les contraintes de statut, dates, capacités et concurrence déjà présentes.

UserBearerConfig est spécifique au client User d'Event. Il propage uniquement le JWT du contexte de sécurité. Le niveau Feign de démonstration devient BASIC. L'outbox ne fait aucun appel HTTP technique et ne transporte aucun JWT. Blood et Forum continuent de consommer le snapshot HealthEventPublished. Leurs appels User historiques restent en clair sur l'infrastructure locale de confiance. Le fallback Forum des anciens messages sans snapshot peut échouer face au nouvel Event sécurisé et emprunter son comportement de discussion générique existant. Un client confidentiel technique — privilège restreint sera nécessaire si ce fallback doit récupérer les détails.

## Configuration et limites

Event charge facultativement la configuration native via config-server/src/main/resources/config/event-volunteer-service.yml. La valeur de l'issuer est également disponible localement avec une valeur par défaut sûre. Un Config Server indisponible ne désactive pas le Resource Server. Le JWKS est consulté lorsque nécessaire. Les profils locaux sont préservés.

Avant, les routes Event étaient accessibles sans JWT, même directement. Après, la Gateway et Event exigent un JWT et appliquent les permissions indépendamment. Les accès directs hors Event et hors des deux endpoints internes User restent une limite de sécurité, notamment les anciennes routes User permettant de modifier les profils. Restreindre ces ports au réseau de confiance, puis sécuriser chaque service avec son propriétaire avant une exposition réelle. La protection de bout en bout des autres modules et leur politique métier détaillée restent — réaliser. L'Angular actuel appelle sans Bearer et recevra 401 sur les API protégées. Keycloak utilise un HTTP local de développement.

## Fichiers

- api-gateway/pom.xml, application.yml, SecurityConfig.java, GatewaySecurityTest.java, JwtValidationTest.java
- event-volunteer-service/pom.xml, application.properties, application-user-demo.properties, SecurityConfig.java, Identity.java, UserClient.java, IdentitySummary.java, UserBearerConfig.java, quatre contrôleurs et ApiExceptionHandler.java, EventVolunteerServiceApplicationTests.java
- user-service/pom.xml, config/SecurityConfig.java, controller/InternalIdentityController.java
- config-server/src/main/resources/config/event-volunteer-service.yml
- docker/keycloak/medilink-realm.json et docs/KEYCLOAK_SETUP.md (les deux callbacks Postman)
- docs/postman/MediLink-Keycloak.postman_collection.json et MediLink-Keycloak.local.postman_environment.json
- docs/run-keycloak-security.py, docs/DEMO_KEYCLOAK_SECURITY.md et ce rapport

## Validation

### Maven (25 décembre 2026)

| Module | clean package | Tests réussis | échecs / ignorés |
|---|---|---:|---|
| Gateway | OK | 6 | 0 / 0 |
| Event | OK, 15 tests après correction finale | 15 | 0 / 0 |
| User | OK | 1 | 0 / 0 |
| Eureka | OK | 1 | 0 / 0 |
| Config | OK | 1 | 0 / 0 |
| Blood | OK | 14 | 0 / 0 |
| Forum | OK | 34 | 0 / 0 |
| Total | 7/7 | 72 | 0 / 0 |

Les 13 tests historiques Event conservent les assertions et utilisent MockMvc avec des JWT simulés. Les deux nouveaux tests couvrent les 401/403, DRAFT, suspension, accès et annulation propriétaires, autre patient et autre volontaire. Le serveur HTTP simulé User vérifie la présence du Bearer. Gateway possède quatre tests WebTestClient (requête anonyme, rôle insuffisant, CORS valide et origine interdite) et un test du décodeur réactif avec clés RSA générées et JWKS HTTP local (signature, expiration, not-before, issuer et audience invalides). Ce dernier vérifie le refus par le décodeur, pas un statut HTTP distinct pour chaque claim. Les suites historiques Testcontainers RabbitMQ/PostgreSQL ont réussi, y compris retry/DLQ, annulation, déduplication et outbox.

### Intégration réelle

Exécution réussie de docs/run-keycloak-security.py dans un environnement isolé, avec vraies instances Keycloak, Eureka, Config et les cinq services Gateway/User/Event/Blood/Forum. Quatre connexions PKCE sur le callback Postman /v1/callback, puis création des quatre profils fictifs par les sub dans MySQL de test. Les appels Gateway et directs Event sans token et avec token malformé donnent 401, création Patient 403, création Admin 201, DRAFT masqué puis publié, lecture Doctor 200, inscription Patient et candidature Volunteer 201, accès/annulation étrangère refusés, lecture propriétaire autorisée, statut INACTIVE et SUSPENDED refusé (403). Le preflight Angular donne 200. Les scénarios second patient et second volontaire sont couverts par MockMvc avec deux identités distinctes. Le vrai User protège /internal/users/me et /internal/users/{id}, et le flux réel Event confirme la propagation du JWT via ces endpoints. Les logs Event montrent le chargement du Config Server. Les tests de démarrage avec Config indisponible ont également abouti et conservé les validations de JWT.

UUID publication confirmé : `dd2cb28d-643d-4990-9db8-f38867df8856`. Blood a importé ce même UUID (événement fictif 1, campagne 4). Forum a reçu ce même UUID et créé la discussion 1. Les requêtes GET ont confirmé la campagne correspondante et le titre publié dans Forum. Certaines autres enveloppes inscription/candidature n'avaient aucun binding dans ce broker minimal, ce qui a déclenché les retries outbox existants. La publication BLOOD_DONATION a été confirmée et reçue par les deux consommateurs.

Les deux premiers essais du script ont échoué sur des problèmes du lanceur (alias Python cookiejar et parsing du Content-Type Actuator). Ils ont été corrigés puis le scénario entier a réussi, code de sortie 0. Le premier test WebTestClient CORS a également été corrigé en utilisant une URL absolue et le test HTTP réel a réussi. Les 13 lignes de User historique ont été vérifiées après les essais. Les services de test ont été arrêtés en conservant les volumes. Le realm n'a subi aucune réinitialisation. Les deux callbacks sont présents dans l'import et l'authentification réelle via /v1/callback est confirmée.

Non exécutés séparément : parcours graphique Postman de la collection nouvelle, intégration Angular, envoi de JWT expiré signé par Keycloak (le décodeur a été testé avec JWT signés localement), appels Feign techniques pour les anciennes enveloppes sans snapshot, tests de sécurité métier des autres services.

Journaux locaux : %TEMP%/medilink-sec-*.log, %TEMP%/medilink-sec-event-extra.log et %TEMP%/medilink-security-dfmd9t8b/*.log.

## Reproduction et collègues

Depuis le worktree, démarrer Keycloak conformément à KEYCLOAK_SETUP.md. Compiler les sept modules Maven avec `mvn -B -f <module>/pom.xml clean package`. Les étapes de démonstration sont décrites dans DEMO_KEYCLOAK_SECURITY.md. Les profils fictifs sont générés par le script — partir des sub des utilisateurs du realm local. Chaque membre du groupe conserve ses propres secrets. Les identifiants métier numériques peuvent différer selon les bases. Le script utilise de nouveaux conteneurs de test nommés medilink-sec-*, arrête uniquement ces instances et conserve leurs volumes. Les routes historiques des collègues restent disponibles en ADMIN — la Gateway jusqu'? leur intégration de sécurité.

Sources officielles [Spring Boot OAuth2](https://docs.spring.io/spring-boot/reference/security/oauth2.html) et [Spring Security OAuth2](https://docs.spring.io/spring-security/reference/servlet/oauth2/).
