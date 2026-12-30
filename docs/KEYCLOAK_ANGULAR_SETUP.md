# MediLink — Keycloak et Angular (8.9)

## Préparation et architecture

Le worktree intégré est `C:\Users\user\Desktop\AWD\MediLink-Keycloak`, branche `integration/medilink-with-keycloak`. Angular Core 17.3.12, CLI 17.3.17, TypeScript 5.2.2 installé via le lockfile, Node 24.15.0, npm 11.12.1. Les composants sont standalone. Le package officiel `keycloak-js@26.2.5` fonctionne avec ce frontend sans dépendance Angular intermédiaire. Le tableau de compatibilité keycloak-angular pour Angular 17 recommande sa branche 15.x et des versions Keycloak 18–25. L'adaptateur direct évite cette contrainte et conserve le framework actuel. TypeScript résout désormais les exports ESM avec `moduleResolution: bundler`. Playwright 1.66.1 est une dépendance de développement réservée aux tests.

Références [adaptateur JavaScript officiel](https://www.keycloak.org/securing-apps/javascript-adapter) et [compatibilité keycloak-angular](https://github.com/mauriciovigolo/keycloak-angular).

```mermaid
flowchart LR
  A[Angular 4200] -->|Authorization Code PKCE S256| K[Keycloak 8180]
  A -->|Bearer JWT /api/**| G[Gateway 9000]
  G -->|GET /api/users/me| U[User 8081]
  G --> E[Event 8087]
  E -->|Feign JWT| U
  E -->|RabbitMQ / Outbox| B[Blood 8085]
  E -->|RabbitMQ / Outbox| F[Forum 8084]
  G --> R[RDV 8090]
```

```mermaid
sequenceDiagram
  participant A as Angular
  participant K as Keycloak
  participant G as Gateway
  participant U as User
  A->>K: check-sso avec PKCE
  K-->>A: Session existante ou absence de session
  A->>K: Login si route privée demandée
  K-->>A: Code OIDC, retour à la route initiale
  A->>K: Échange code et vérificateur
  K-->>A: Jetons en mémoire
  A->>G: GET /api/users/me + Bearer
  G->>U: JWT validé et transmis
  U-->>A: Identifiant numérique, sub, rôle, statut
  A->>G: API autorisée + Bearer
  A->>K: Renouvellement si nécessaire
  A->>K: Logout OIDC
  K-->>A: /signed-out
```

## Client Keycloak vérifié

| Paramètre | Valeur |
|---|---|
| Realm | medilink |
| Client public | medilink-angular |
| Issuer | http://localhost:8180/realms/medilink |
| Audience API | medilink-api |
| Flow | Authorization Code, PKCE S256 obligatoire |
| Valid Redirect URIs | http://localhost:4200/* |
| Web Origins | http://localhost:4200 |
| Valid Post Logout Redirect URIs | http://localhost:4200/signed-out |

Le dernier attribut est enregistré dans le realm importable et dans le client actif. Le realm et les quatre comptes métier ont été conservés. Les deux callbacks Postman précédemment configurés figurent toujours dans l'import. Le client Angular ne possède aucun secret et le formulaire de connexion est celui de Keycloak.

## Démarrer sur un poste du groupe

Les commandes suivantes partent de la racine du worktree. Installer Java 17, Maven, Python 3, Node/npm et Docker Desktop. Les dépendances sont verrouillées dans les package-lock.json. Pour Keycloak suivre aussi KEYCLOAK_SETUP.md. Les identifiants locaux sont créés une seule fois par init.py.

```powershell
Set-Location C:\Users\user\Desktop\AWD\MediLink-Keycloak
python docker/keycloak/init.py
docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml up -d --wait
foreach ($module in 'eureka-server','config-server','api-gateway','user-service','event-volunteer-service','blood-donation-service','forum-service') {
  mvn -B -f "$module/pom.xml" clean package
  if ($LASTEXITCODE -ne 0) { throw "Échec $module" }
}
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run build
npm.cmd --prefix appointment-service ci
npm.cmd --prefix appointment-service run build
python -u docs/run-keycloak-security.py --angular-demo --background
```

Attendre le message READY. Le script crée uniquement des ressources fictives de test. PostgreSQL Events/Forum utilise 15435, MySQL User 13309, MySQL RDV 13310 et RabbitMQ AMQP 15675. Les ports applicatifs sont 8761, 8888, 8081, 8084, 8085, 8087, 8090, 9000 et 4200. Le port 15675 transporte AMQP. Il ne s'agit pas d'une console Web. En cas de conflit, le lanceur refuse de démarrer, sans arrêter un autre projet.

Ouvrir http://localhost:4200/events. Les utilisateurs métier sont admin.medilink, patient.medilink, volunteer.medilink et doctor.medilink. Les mots de passe sont disponibles uniquement dans docker/keycloak/.env (variables DEMO_*_PASSWORD). Le script associe les quatre sub réels aux nouveaux profils fictifs dans une base indépendante, sans modifier ni dupliquer les profils historiques.

### Arrêt

Dans un autre terminal, créer le fichier stop dont le chemin exact est imprimé par le lanceur dans READY. Il surveille ce fichier et arrête ses propres processus et quatre conteneurs, en conservant leurs volumes. Pour le lancement validé le 26 décembre 2026 :

```powershell
New-Item -ItemType File -Path "$env:TEMP\medilink-security-j0hte84m\stop" -Force
```

L'option --hold permet également de terminer par Entrée dans un terminal interactif. Keycloak et les conteneurs historiques continuent indépendamment. Pour arrêter uniquement Keycloak si nécessaire : `docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml stop`.

## Fonctionnement du frontend

- environment.ts contient les URL publiques et le realm. Utiliser localhost:4200 pour respecter l'origine CORS. Aucun secret d'environnement dans Angular.
- APP_INITIALIZER exécute check-sso avant le routing. Un garde déclenche le login Keycloak sur une route privée et utilise la route demandée comme redirect. /signed-out et /forbidden permettent de sortir du flux de redirection.
- AuthService expose les claims (username, prénom, nom, email, sub, rôles) et le profil métier. L'intercepteur fournit le Bearer uniquement à l'origine http://localhost:9000 et au préfixe /api/. Le renouvellement est partagé entre les requêtes concurrentes, avec une marge de 30 secondes et un seul nouvel essai après 401. Un 403 n'interrompt pas la session.
- Les jetons existent en mémoire dans l'adaptateur. L'actualisation restaure la session Keycloak via check-sso. Le contrôle iframe périodique est désactivé, l'expiration est traitée par updateToken et onTokenExpired. La révocation est détectée au prochain renouvellement. La déconnexion OIDC termine la session serveur avec retour /signed-out. Une restauration depuis le cache d'historique provoque un rechargement.
- Le profil /api/users/me est résolu avec le JWT et le sub. Gateway autorise les quatre rôles uniquement sur ce GET précis. User applique son Resource Server sur ce chemin et conserve /internal/users/me pour Event. Le garde exige ACTIVE, égalité du sub et un rôle unique cohérent. Le profil peut être vérifié à nouveau en actualisant la page. Les contrôles backend restent applicables même en cas de changement de statut après affichage.
- La sidebar et les routes utilisent le rôle vérifié. Les opérations Event exploitent l'identifiant numérique du profil. Les choix médecins RDV sont issus de la liste User des médecins actifs et le patient est choisi explicitement par ADMIN. Les identités fictives de l'ancien sélecteur et les IDs de démonstration ont été retirés.

## Résolution des erreurs

401 déclenche un renouvellement unique puis un retour à la connexion si nécessaire. 403 conserve la session et affiche un refus. 404 indique une ressource absente, 409 un conflit métier et 500/erreurs réseau un service indisponible. Un profil Keycloak sans correspondance User affiche une erreur de profil avec déconnexion disponible. Les données historiques ne doivent être associées qu'après identification et vérification individuelles par les responsables User.

Les 13 profils historiques sont présents et aucun ne correspond aux quatre sub de démonstration vérifiés le 26/12/2026. Le mode isolé est donc le mode reproductible pour la séance 8.9.

## Tests

```powershell
Set-Location C:\Users\user\Desktop\AWD\MediLink-Keycloak\frontend
npx.cmd playwright install chromium
$env:CHROME_BIN = (Get-ChildItem "$env:LOCALAPPDATA\ms-playwright" -Recurse -Filter chrome-headless-shell.exe | Select-Object -First 1).FullName
npm.cmd test -- --watch=false --browsers=ChromeHeadless
npm.cmd run build
node tests/keycloak-browser.cjs
```

Le test navigateur crée et publie les événements uniquement sur la démonstration isolée démarrée ci-dessus. Il révoque uniquement sa propre session de test Doctor pour vérifier l'expiration. Il n'affiche ni mots de passe, ni JWT.

Documents UTF-8. Avec Windows PowerShell 5.1, utiliser `Get-Content -Encoding UTF8 docs/KEYCLOAK_ANGULAR_SETUP.md`, ou ouvrir dans VS Code.
