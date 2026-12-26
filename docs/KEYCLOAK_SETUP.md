# MediLink · Séance 8.1 à 8.4

Chaque membre du groupe exécute sa propre instance de développement. Les six postes partagent le modèle de realm et génèrent chacun leurs secrets. Le serveur utilise l’image officielle [Keycloak 26.8.4](https://www.keycloak.org/downloads), vérifiée le 25 décembre 2026.

## Installation Windows

Depuis la racine du worktree, avec Docker Desktop en mode Linux, Compose et Python 3. Vérifier que 8180 est libre au premier démarrage.

```powershell
docker info --format '{{.OSType}} {{.ServerVersion}}'
Get-NetTCPConnection -State Listen -LocalPort 8180 -ErrorAction SilentlyContinue
git check-ignore docker/keycloak/.env
python docker/keycloak/init.py
$kcArgs = @('compose','--env-file','docker/keycloak/.env','-f','docker/keycloak-compose.yml')
docker @kcArgs config --quiet
if ($LASTEXITCODE) { throw 'Configuration Keycloak invalide' }
docker @kcArgs up -d --wait --wait-timeout 200
docker @kcArgs ps
```

Dans un nouveau terminal, redéfinir `$kcArgs` avec la ligne ci-dessus. Le script crée exclusivement le fichier ignoré `docker/keycloak/.env` à partir des noms de variables de `.env.example`. Une nouvelle exécution conserve le fichier existant. Ouvrir ce fichier local dans un éditeur pour consulter les identifiants. Conserver une copie privée et éviter de partager les sorties de configuration détaillées qui contiennent des secrets.

| Action | Commande PowerShell |
|---|---|
| Arrêter uniquement ce projet | `docker @kcArgs stop` |
| Reprendre et attendre les contrôles de santé | `docker @kcArgs up -d --wait --wait-timeout 200` |
| Vérifier la découverte | `(Invoke-RestMethod http://localhost:8180/realms/medilink/.well-known/openid-configuration).issuer` |

## Architecture locale

Le projet Compose `medilink-keycloak` publie uniquement Keycloak sur 127.0.0.1:8180 vers 8080. Utiliser **localhost** dans les URL OIDC pour conserver un issuer identique. Le mode `start-dev` utilise HTTP local. Le contrôle interne de disponibilité interroge /health/ready sur 9000 dans le conteneur. La Gateway garde son port Windows 9000.

PostgreSQL 17 Alpine écoute sur postgres:5432 dans le réseau interne database. Seuls les deux services rejoignent ce réseau. Le volume `medilink-keycloak_postgres_data` conserve la base keycloak. Le démarrage attend pg_isready. KC_DB_PASSWORD est dédié à cette base.

Le fichier `docker/keycloak/medilink-realm.json` est monté en lecture seule. Au premier lancement, `--import-realm` résout les variables de mots de passe et crée medilink. Un realm déjà présent est ignoré. Les changements ultérieurs du JSON ou du fichier local ne mettent donc pas à jour les comptes existants. Prévoir des mises à jour explicites via la console pour les postes déjà initialisés. [Import Keycloak](https://www.keycloak.org/server/importExport)

## Comptes et rôles

Dans la [console master](http://localhost:8180/admin/master/console/), utiliser KC_BOOTSTRAP_ADMIN_USERNAME et KC_BOOTSTRAP_ADMIN_PASSWORD. Ce compte initial temporaire administre Keycloak. Sélectionner ensuite medilink.

| Rôle issu de UserRole | Usage métier prévu |
|---|---|
| ADMIN | Administration MediLink |
| PATIENT | Profil patient et rendez-vous |
| DOCTOR | Disponibilités et consultations |
| VOLUNTEER | Volontariat et inscriptions |

| Compte de démonstration | Rôle | Clé locale |
|---|---|---|
| admin.medilink | ADMIN | DEMO_ADMIN_PASSWORD |
| patient.medilink | PATIENT | DEMO_PATIENT_PASSWORD |
| doctor.medilink | DOCTOR | DEMO_DOCTOR_PASSWORD |
| volunteer.medilink | VOLUNTEER | DEMO_VOLUNTEER_PASSWORD |

Tester les comptes dans [l’espace personnel](http://localhost:8180/realms/medilink/account/). Le rôle métier ADMIN ne confère aucun droit d’administration du serveur.

## Clients OIDC

| Client | Flux et origine | Redirection |
|---|---|---|
| medilink-angular | Public, code + PKCE S256, origine exacte http://localhost:4200 | http://localhost:4200/* |
| medilink-postman | Public, code + PKCE S256, navigateur système | https://oauth.pstmn.io/v1/browser-callback |
| medilink-api | Ressource bearer-only, audience | Aucune |

Les deux clients publics ont un mapper d’audience ajoutant medilink-api au champ aud du jeton d’accès. Le scope standard roles fournit realm_access.roles. Filtrer les quatre rôles métier, car Keycloak peut aussi fournir des rôles techniques. Les trois clients désactivent le flux implicite, les accès directs par mot de passe et les comptes de service.

## Test Postman Desktop

1. Dans Authorization, choisir OAuth 2.0, Authorization Code (With PKCE), puis décocher Authorize using browser. Choisir SHA-256 et laisser Postman générer le vérificateur.
2. Renseigner Client ID `medilink-postman`, laisser Client Secret vide, choisir l’envoi des paramètres dans le corps et le scope `openid profile email`. Utiliser https://oauth.pstmn.io/v1/callback, comme lors du test Postman réussi.
3. Auth URL = `http://localhost:8180/realms/medilink/protocol/openid-connect/auth`. Access Token URL = `http://localhost:8180/realms/medilink/protocol/openid-connect/token`.
4. Choisir Get New Access Token, se connecter avec un compte de démonstration puis Use Token. Envoyer GET à `http://localhost:8180/realms/medilink/protocol/openid-connect/userinfo`. Vérifier sub. Conserver les jetons en local et désactiver leur partage. Fermer la session avant de changer de compte. [Documentation Postman](https://learning.postman.com/docs/use/send-requests/authorization/oauth-20)

## Préparation de la Gateway

L’issuer attendu est `http://localhost:8180/realms/medilink`. La prochaine étape devra valider la signature via les clés publiées dans Discovery, l’issuer, la durée de validité et l’audience medilink-api. Mapper uniquement les rôles métier autorisés.

Pour ce realm unique, relier sub à UserProfile.keycloakId après validation du JWT. Conserver les identifiants numériques internes pour les relations métier. Les sub peuvent différer entre postes. Préparer une correspondance explicite et vérifiée par environnement, contrôler l’unicité, les statuts et les conflits de rôles avant toute migration. Refuser les associations ambiguës et éviter une liaison automatique sur la seule adresse e-mail. Les 13 profils MySQL restent à rapprocher lors d’une étape distincte.

## Validation locale du 25 décembre 2026

- Compose valide, deux conteneurs healthy. Port 8180 limité à la boucle locale, aucune publication PostgreSQL. Réseau database interne avec deux membres. Les quatre conteneurs déjà actifs sont restés sains. MySQL comptait 13 profils avant et après.
- Accueil et console master HTTP 200, accès administrateur vérifié par API. [Discovery](http://localhost:8180/realms/medilink/.well-known/openid-configuration) conforme. Les quatre rôles, quatre utilisateurs et trois clients ont été contrôlés via l’API d’administration.
- Tests HTTP réels du flux code avec PKCE S256 pour chacun des quatre comptes sur chacun des deux clients publics. Huit succès avant et huit après arrêt et reprise des deux conteneurs. Contrôles de iss, aud, sub et du rôle métier. Les demandes sans challenge ont été rejetées pour les deux clients.
- Les identifiants du realm, des utilisateurs et des clients ont conservé la même empreinte après reprise. Le générateur a également conservé le fichier local à sa deuxième exécution.
- Le premier essai automatisé renvoyait HTTP 400 car le client de test omettait le cookie de connexion sur localhost. Après correction du client, les tests ont réussi. Les redirections ont été interceptées localement avant le callback. Le parcours graphique Postman, la navigation dans la console et l’intégration applicative restent à tester.
