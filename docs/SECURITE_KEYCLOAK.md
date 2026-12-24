# Étapes 10 et 11 : API Gateway, tests d'intégration, sécurité Keycloak + JWT (forum)

## Keycloak

`docker compose -f docker/keycloak.yml up -d --wait` (lancé aussi par `start-demo.cmd`).

| Élément | Valeur |
|---|---|
| Console d'administration | http://localhost:8180 (admin / admin, développement local uniquement) |
| Realm | `medilink` — http://localhost:8180/realms/medilink |
| Client | `medilink-frontend` (public, PKCE pour Angular, mot de passe autorisé pour Postman et les tests) |
| Rôles | `PATIENT`, `DOCTOR`, `VOLUNTEER`, `MODERATOR`, `ADMIN` |

Comptes de démonstration (mot de passe = identifiant) :

| Compte | E-mail | Rôles |
|---|---|---|
| `patient` | patient@medilink.tn | PATIENT |
| `patient2` | patient2@medilink.tn | PATIENT |
| `inactif` | inactif@medilink.tn | PATIENT (profil user-service INACTIVE) |
| `moderateur` | moderateur@medilink.tn | MODERATOR, ADMIN |
| `medecin` | medecin@medilink.tn | DOCTOR |

Obtenir un jeton :

~~~powershell
$t = (Invoke-RestMethod -Method Post http://localhost:8180/realms/medilink/protocol/openid-connect/token `
      -Body @{ grant_type='password'; client_id='medilink-frontend'; username='patient'; password='patient' }).access_token
~~~

## Règles d'accès (Gateway **et** forum-service)

| Requête | Accès |
|---|---|
| `GET /api/forum/**` (lire) | public |
| `POST /api/forum/posts` (créer une discussion) | rôle `DOCTOR`, `MODERATOR` ou `ADMIN` : les patients ne créent pas de discussion |
| `POST/PUT/PATCH/DELETE /api/forum/**` (commenter, répondre, signaler, modifier) | jeton valide |
| `/api/forum/moderation/**`, écriture des catégories | rôle `MODERATOR` ou `ADMIN` |
| autres microservices | inchangés (ouverts) |

- **Défense en profondeur** : la Gateway refuse les requêtes sans jeton (401) avant de router, et le forum
  revérifie lui-même le jeton (un appel direct sur 8084 est aussi refusé).
- **Identité** : le forum recherche l'e-mail du jeton dans user-service (OpenFeign, `GET /api/users/email/{email}`)
  et refuse (403) d'agir au nom d'un autre `authorId` / `reporterId` / `X-User-Id`. Les modérateurs peuvent agir pour tous.
- Interrupteurs : `MEDILINK_SECURITY_ENABLED` (Gateway), `FORUM_SECURITY_ENABLED` (forum), `KEYCLOAK_ISSUER_URI`.
  `start-demo` les active ; `MEDILINK_SECURITY_ENABLED=false` avant `start-demo` pour tout ouvrir.
- Swagger du forum : bouton **Authorize**, coller le jeton.
- Postman : `forum-service/postman/MediLink-Forum-Securite.postman_collection.json` (Run collection, dans l'ordre).

## Tests d'intégration (étape 10)

| Test | Vérifie |
|---|---|
| `api-gateway` `GatewayForumRouteTest` | route `/api/forum/**` vers un vrai serveur HTTP, transmission de `Authorization`, CORS du front Angular, 404 hors route |
| `api-gateway` `GatewaySecurityTest` | 401 sans jeton (la requête n'atteint pas le forum), 403 modération pour un patient, 200 modérateur, pré-requête CORS |
| `forum-service` `ForumUserFeignIntegrationTest` | vrai client OpenFeign vers un faux user-service : ACTIVE → 201, INACTIVE → 400, inexistant → 400, panne → 503 |
| `forum-service` `ForumSecurityIntegrationTest` | lecture publique, 401 sans jeton ou jeton invalide, 201 en son nom, 403 au nom d'un autre, rôles de modération |

`cd forum-service && .\mvnw.cmd test` et `cd api-gateway && .\mvnw.cmd test`.
