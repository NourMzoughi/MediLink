# Guide équipe MediLink — séance 8

## Architecture et conventions

```mermaid
flowchart LR
  A[Angular 4200] -->|Code + PKCE S256| K[Keycloak 8180]
  K --> P[(PostgreSQL dédié)]
  A -->|Bearer JWT| G[Gateway 9000]
  G --> U[User 8081]
  G --> E[Event 8087]
  E -->|Feign Bearer| U
  E -->|Outbox| R[RabbitMQ]
  R --> B[Blood 8085]
  R --> F[Forum 8084]
  G --> D[RDV 8090]
  G -.-> N[Eureka 8761]
  N -.-> C[Config 8888]
```

- Keycloak délivre des jetons au realm medilink. L'issuer est http://localhost:8180/realms/medilink et l'audience API medilink-api.
- Spring Security valide la signature, les dates, l'issuer et l'audience. Filtrer les quatre rôles métier depuis realm_access.roles.
- Le profil actif de User Service est lié par keycloakId = sub. Son identifiant numérique sert aux relations métier. Contrôler rôle, statut et propriété côté serveur.
- OpenFeign propage le Bearer de l'utilisateur authentifié vers User. RabbitMQ transporte les événements métier et leurs identifiants, sans JWT. Eureka assure la découverte et Config Server la configuration partagée.
- Angular centralise session, guards, interceptor et appels via http://localhost:9000/api/. Le JWT est conservé en mémoire.

## Installation sur chaque poste

Prérequis : Docker Desktop Linux et Compose, Java 17, Maven 3.9, Python 3, Git, Node 20 compatible Angular 17.3 (TypeScript >=5.2 <5.5). Node 24 est utilisé sur le poste de validation mais dépasse la matrice officielle Angular 17. Prévoir une migration Angular ultérieure. Voir [versions Angular](https://angular.dev/reference/versions). Ne jamais copier le fichier .env d'un collègue.

Après publication de la branche sur GitHub :

```powershell
git clone <URL-du-depot>
cd MediLink
git fetch origin
git switch --track origin/integration/medilink-team-keycloak-sync
git switch -c feature/mon-module
python docker/keycloak/init.py
docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml config --quiet
docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml up -d --wait
foreach ($module in 'eureka-server','config-server','api-gateway','user-service','event-volunteer-service','blood-donation-service','forum-service','medical-record-service') {
  mvn -B -f "$module/pom.xml" clean package
  if ($LASTEXITCODE -ne 0) { throw "Échec $module" }
}
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run build
npm.cmd --prefix appointment-service ci
npm.cmd --prefix appointment-service run build
python -u docs/run-keycloak-security.py --angular-demo --background
```

Attendre READY. Le lanceur démarre Angular et les services, crée des bases et des profils fictifs séparés. Le realm importé au premier démarrage est persistant. En cas de realm existant, appliquer explicitement les évolutions via la console. Voir [installation Keycloak](KEYCLOAK_SETUP.md).

| Service | Adresse ou port |
|---|---|
| Angular | http://localhost:4200/events |
| Gateway | http://localhost:9000 |
| Keycloak | http://localhost:8180/admin/master/console/ |
| Discovery | http://localhost:8180/realms/medilink/.well-known/openid-configuration |
| Eureka / Config | 8761 / 8888 |
| User / Event / Blood / Forum / RDV | 8081 / 8087 / 8085 / 8084 / 8090 / 8086 (MS5) |
| PostgreSQL fictif / MySQL User / MySQL RDV / AMQP | 15435 / 13309 / 13310 / 15675 |

Les comptes fictifs sont admin.medilink (ADMIN), patient.medilink (PATIENT), doctor.medilink (DOCTOR), volunteer.medilink (VOLUNTEER). Les mots de passe sont générés dans docker/keycloak/.env, ignoré par Git. Les 13 profils historiques sont indépendants. Le lanceur crée de nouveaux profils liés au sub réel de chaque compte. Chaque démarrage isolé crée de nouvelles ressources, avec conservation des volumes lors de l'arrêt.

## Démonstration et Postman

Suivre [démo Angular](DEMO_KEYCLOAK_ANGULAR.md) et [sécurité](DEMO_KEYCLOAK_SECURITY.md). ADMIN crée, publie et gère les inscriptions et les candidatures. PATIENT s'inscrit, VOLUNTEER s'inscrit et postule, DOCTOR consulte. Les cartes affichent le statut français après chaque action et F5. Blood et Forum reçoivent les événements publiés. Dans Utilisateurs, ADMIN gère les profils métier. Utiliser le sub réel du realm pour une nouvelle liaison. Dans Forum Santé, DOCTOR peut publier, PATIENT et VOLUNTEER peuvent répondre. Le bouton Notifications ouvre la boîte du profil. Le brouillon IA est facultatif et reste modifiable avant publication. Les API et les options d'isolation sont détaillées dans le [rapport 8.12A](TEAM_KEYCLOAK_SYNC_REPORT.md).

Importer les deux fichiers de docs/postman. Dans Postman utiliser Authorization Code avec PKCE S256, client medilink-postman, scope openid profile email, URL auth/token sous l'issuer, callback https://oauth.pstmn.io/v1/callback (ou browser-callback selon le mode). Laisser le secret vide. Utiliser Get New Access Token localement, puis GET /api/events, GET /api/users/me. Tester 401 sans jeton, 403 si rôle insuffisant. Ne pas synchroniser les jetons.

```powershell
npm.cmd --prefix frontend exec -- playwright install chromium
node frontend/tests/keycloak-browser.cjs
```

## Arrêt et dépannage

Créer le fichier stop dont le chemin exact est indiqué à la ligne READY du lanceur (New-Item -ItemType File -Path '<chemin-imprimé>' -Force). Le lanceur arrête ses propres processus et conteneurs. Pour arrêter l'infrastructure Keycloak :

```powershell
docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml stop
```

Si un port est occupé, identifier le processus avec Get-NetTCPConnection et docker ps. Ne pas arrêter un projet tiers. Si 401, contrôler issuer, audience, session et heure système. Si 403, contrôler rôle actif, propriété et profil lié au sub. Si 502/503, vérifier Eureka, Config et logs du service. Si erreur npm, conserver le lockfile et relancer npm ci. En cas de doublon métier, actualiser les données ; les places sont contrôlées au moment de la confirmation ou de l'acceptation.

## Intégrer son microservice

Chaque étudiant crée sa branche puis configure son resource server avec la même validation JWT que Gateway/Event. Définir ses autorisations et sa propriété métier selon ses propres règles, vérifier les accès directs, les tests 401/403, les origines CORS et les appels Feign nécessaires. Le User Service expose GET /api/users/me au profil authentifié ; utiliser son id réel pour les actions. Les routes Angular utilisent environment.gateway et HttpClient, avec les guards existants. User et Forum appliquent leurs règles côté serveur. Les accès directs Blood et RDV restent à sécuriser. Voir la [matrice de synchronisation](TEAM_KEYCLOAK_SYNC_REPORT.md). En production, prévoir TLS, comptes techniques, segmentation réseau et secrets gérés.

## Administrateur permanent Keycloak

Dans la console master, ouvrir Users, créer un nouveau compte nominatif, définir un mot de passe robuste dans Credentials et attribuer le rôle master admin si l'administration globale est requise. Tester la connexion dans une fenêtre privée, puis configurer MFA et garder un accès de secours. Le compte temporaire peut être retiré après vérification lors d'une étape ultérieure. Les comptes actuels sont conservés. Voir [Keycloak bootstrap et récupération](https://www.keycloak.org/server/bootstrap-admin-recovery).

Voir [validation complète 8.13](FULL_TEAM_INTEGRATION_REPORT.md) pour les règles ADMIN de MS5, la modération Forum et le lancement détaché.

## Facturation (8.14)

Le lanceur --angular-demo inclut Billing sur 8091 et sa base MySQL isolée sur 13311. Dans Angular, ADMIN accède à Facturation pour la gestion fictive ; PATIENT consulte ses propres factures et PDF. Les autres rôles sont refusés. Le client Keycloak commun est réutilisé par React Billing pour la validation isolée. Voir [rapport 8.14](BILLING_INTEGRATION_REPORT.md).

## Événements & bénévolat avancés (8.15A)

La route Angular /events propose les onglets par rôle, la recherche backend, les statistiques ADMIN et les exports PDF/XLSX selon propriété. Lancer le même script isolé avec --event-advanced-demo pour obtenir les jeux fictifs variés. Voir [rapport et API](EVENT_ADVANCED_815A_REPORT.md).
