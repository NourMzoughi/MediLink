# MediLink — validation de la fusion du 7 décembre 2026

**Les dix conflits sont résolus. Les six builds, les 26 tests Maven et les trois parcours Newman ont réussi sur le code synchronisé.** La branche `integration/medilink-final-sync` attend le commit de fusion. Le point à transmettre à l’équipe Forum concerne le statut utilisateur.

## 1. Arbitrage des dix conflits

Les stages Git 2 et 3 ont été comparés avant résolution. Le parent local est `4525b33` et le parent entrant est `ec64465`.

| Fichier | Résolution |
|---|---|
| config-server/.mvn/wrapper/maven-wrapper.properties | Wrapper 3.3.4, mode only-script commun aux deux parents. Distribution 3.9.11 retenue pour l’infrastructure. |
| config-server/pom.xml | Boot 3.5.6, Cloud 2025.0.0, Config Server, Actuator et starter de test. Intégration du client Eureka apporté par main. |
| eureka-server/.mvn/wrapper/maven-wrapper.properties | Même choix de Maven 3.9.11. Les scripts Unix et Windows étaient déjà communs. |
| eureka-server/pom.xml | Conservation du serveur Eureka, d’Actuator, du starter de test et des versions d’infrastructure validées. |
| user-service/pom.xml | La seule différence était H2. Conservation en scope test. MySQL équipe le service réel. |
| DoctorProfile.java | Entité identique, conservation de la version sans ligne vide après l’accolade finale. |
| UserRole.java | Mêmes constantes et même ordre. Seule la ligne vide finale différait. |
| UserStatus.java | Conservation de ACTIVE, INACTIVE et SUSPENDED. Même arbitrage de fin de fichier. |
| GlobalExceptionHandler.java | Conservation du traitement de MethodArgumentTypeMismatchException. GET /api/users/bad a renvoyé 400 via la Gateway. |
| ResourceNotFoundException.java | Constructeurs identiques, seule la ligne vide finale différait. |

Le module User résultant correspond à la sauvegarde. Il comprend les entités des collègues, le filtre DemoLookupLog, la corrélation HTTP et la configuration H2 isolée.

## 2. Versions effectives

| Modules | Java | Maven du wrapper | Spring Boot | Spring Cloud |
|---|---:|---:|---:|---:|
| Eureka, Config, Blood, Gateway | 17.0.18 | 3.9.11 | 3.5.6 | 2025.0.0 |
| Event, User | 17.0.18 | 3.10.2 | 4.2.0 | 2026.0.0 |

La matrice Spring associe Cloud 2025.0.x à Boot 3.5.x. Le couple 4.2.0 / 2026.0.0 des POM entrants a compilé et démarré sur Event et User. La découverte Eureka, le chargement de configuration et les parcours Gateway ont vérifié l’interopérabilité des deux lignes. Les POM entrants d’Eureka et Config en Boot 4 n’ont pas fait l’objet d’un build séparé. La ligne Cloud 2025.0.x est sortie du support communautaire le 30 juin 2026. [Matrice Spring Cloud](https://spring.io/projects/spring-cloud/) · [Calendrier de support](https://spring.io/blog/2026/06/11/spring-cloud-2025-0-3-aka-northfields-has-been-released/)

## 3. Applications et tests dupliqués

Chaque serveur contient une seule annotation SpringBootApplication. Les manifestes des JAR confirment les classes de démarrage.

| Module | Application conservée | Doublons entrants écartés |
|---|---|---|
| Config | com.medilink.config.ConfigServerApplication | Application et test de contexte du package com.medilink.configserver |
| Eureka | com.medilink.eureka.EurekaServerApplication | Application et test de contexte du package com.medilink.eurekaserver |

Chaque package retenu contient son test de contexte. Les deux versions assuraient la même fonction avec EnableConfigServer ou EnableEurekaServer. Le test Config désactive le client Eureka. Son inscription réelle a été vérifiée séparément.

## 4. Configuration des serveurs et démonstration

Un seul application.yml pilote chaque serveur. Eureka garde son mode autonome. Config utilise le profil native, s’inscrit dans Eureka et accepte EUREKA_URL. Les règles .gitignore et .gitattributes entrantes sont conservées.

Par défaut Config sert classpath:/config, avec MySQL sur 3307 pour User et les ressources locales Blood et Gateway. Le fichier officiel config-repo/user-service.properties conserve la configuration MySQL sur 3306. USER_DB_USERNAME et USER_DB_PASSWORD remplacent le compte fixe et le mot de passe vide entrants.

Depuis config-server, le réglage PowerShell `$env:CONFIG_NATIVE_LOCATIONS='classpath:/config,file:../config-repo'` active le dépôt officiel avec priorité sur le contenu embarqué. Un second serveur lancé sur 18889 a effectivement renvoyé le fichier externe en premier et le fichier embarqué en deuxième pour /user-service/default. Sur 18888, la configuration par défaut a servi la seule ressource embarquée. Les deux modes fonctionnent localement.

Les valeurs de présentation sont Event 8087, User 8081, Blood 8085, Eureka 8761, Config 8888, Gateway 9000, PostgreSQL 5433, MySQL 3307 et RabbitMQ 5672 / 15672. Les 22 mappings HTTP Event ont été recomptés dans les contrôleurs. Routes Gateway, CORS, collections Postman et lanceurs correspondent au parent local.

## 5. Compilation et non-régression Maven

Commande exécutée dans chaque module sous PowerShell : `.\mvnw.cmd -B package`. Les résultats Surefire figurent dans les répertoires target des modules.

| Module | JAR | Tests réussis | Échecs / erreurs / ignorés |
|---|---|---:|---|
| Eureka | construit | 1 | 0 / 0 / 0 |
| Config | construit | 1 | 0 / 0 / 0 |
| User | construit | 1 | 0 / 0 / 0 |
| Event & Volunteer | construit | 13 | 0 / 0 / 0 |
| Blood Donation | construit | 9 | 0 / 0 / 0 |
| Gateway | construit | 1 | 0 / 0 / 0 |

Event et Blood retrouvent les références 13 et 9. Les tests Testcontainers ont tourné avec Docker. Ils couvrent notamment la reprise du relais outbox après indisponibilité du broker, la DLQ, la redélivrance, l’unicité de campagne et le rollback de l’inbox.

## 6. Communication synchrone réelle

Les six JAR ont démarré depuis ce worktree sur 18761 (Eureka), 18888 (Config), 18081 (User), 18087 (Event), 18085 (Blood) et 19000 (Gateway). Trois conteneurs dédiés, préfixés mlsync-732b55, exposaient sur la boucle locale PostgreSQL 17 sur 15433, MySQL 8 sur 13307 et RabbitMQ 4.2 sur 15673. Blood utilisait H2 en mémoire. Les profils user-demo activaient les traces. L’unique USER-SERVICE du registre était le service réel sur 18081.

Un profil ACTIVE a permis la création d’un événement (201 DRAFT). Un profil INACTIVE a reçu 409. Un essai complémentaire avec un profil SUSPENDED créé dans le MySQL dédié a reçu 409 USER_INACTIVE. Le scénario avec utilisateur absent a obtenu 404. L’appel OpenFeign GET /api/users/8 et sa réponse HTTP 200 portent la corrélation `c007ce94-f7d3-4e69-8019-7fcb7260d995` dans les journaux Event et User.

## 7. Communication asynchrone réelle

Les publications BLOOD_DONATION utilisent l’exchange medilink.events et la clé medilink.event-volunteer.health-event.published.v1. Pour les deux collectes ci-dessous, PostgreSQL indique une publication confirmée. Le consommateur Blood a journalisé l’import avec le même UUID et Newman a retrouvé la campagne via la Gateway.

| Événement source | UUID dans l’outbox et chez Blood | Campagne créée |
|---:|---|---:|
| 4 | ffbeca8d-37ff-4f3b-a599-e2490c23e650 | 4 |
| 5 | f7b77c65-7c6f-4bf6-abb3-193079282f6e | 5 |

La queue Blood du broker isolé comptait un consommateur et zéro message prêt à la fin. Sa DLQ était vide. Aucune opération sur les messages de medilink.professor.demo du broker de présentation.

## 8. Gateway, CORS et Newman

Le registre dédié a retourné une instance UP par service applicatif. GET /api/users, /api/events et /api/campagnes ont réussi via 19000. Le preflight OPTIONS /api/events pour POST depuis http://localhost:4200 a renvoyé 200 et l’origine attendue dans Access-Control-Allow-Origin.

| Collection via 127.0.0.1:19000 | Requêtes | Assertions réussies | Référence |
|---|---:|---:|---:|
| MediLink Event | 58 | 81 | 81 |
| Event-User-Blood | 10 | 12 | 9 |
| Event-Blood | 5 | 6 | 6 |

Newman 6.2.3, délai de 550 ms, zéro échec et zéro assertion en attente. Event-User-Blood a consulté la campagne quatre fois. Chaque lecture exécute « Consultation », puis la dernière vérifie l’unicité de la campagne. Les trois lectures supplémentaires expliquent exactement l’écart avec 9. Les rapports JSON et journaux bruts restent hors Git dans target/final-sync.

## 9. Audit de publication

Gitleaks 8.30.0 a analysé l’export de l’index et les 20 commits uniques accessibles depuis les deux parents, avec les différences de merge. Aucun secret détecté par ses règles. Un contrôle complémentaire a recherché affectations de secrets, adresses électroniques et noms de fichiers sensibles dans les objets historiques et le contenu à publier.

Le seul fichier de type .env suivi dans cet historique est docker/.env.example. Ses deux champs de mot de passe sont vides. Les correspondances des fichiers de test et du lanceur concernent H2, la génération et la transmission de valeurs d’environnement, ainsi que l’option de génération du mot de passe root MySQL. Le compte fixe et le mot de passe vide du config-repo restent consultables dans le parent entrant. Les deux fichiers SQL suivis sont des schémas applicatifs. Aucun journal, dump, fichier de base locale ou clé privée identifié dans les chemins suivis. Les métadonnées Git contiennent trois adresses d’auteur historiques. Un contrôle par motifs ne garantit pas l’absence de données personnelles en texte libre.

## 10. État de la fusion

Branche active integration/medilink-final-sync. HEAD et la sauvegarde pointent sur 4525b33. MERGE_HEAD et la référence locale origin/main pointent sur ec64465. Git indique « All conflicts fixed but you are still merging ». Les contrôles des chemins non fusionnés, des marqueurs de conflit et des espaces dans les différences indexées et locales sont vides. Tous les répertoires de modules des deux parents sont présents. Aucun commit, push ni merge dans main effectué.

## 11. Limites et compatibilité Forum

Lecture seule de origin/feature/forum-service au commit 0d56fc6. Forum appelle GET /api/users/{id} avec un Long et ignore les champs JSON inconnus. User renvoie status. Forum attend Boolean active et refuse seulement Boolean.FALSE. En l’absence de active, un utilisateur INACTIVE ou SUSPENDED peut donc être accepté. L’équipe Forum doit aligner la validation sur status == ACTIVE et traiter les réponses incomplètes.

Le listener Forum accepte eventId (UUID), eventType HealthEventPublished, schemaVersion 1 et healthEventId, et ignore les champs additionnels. L’exchange et la clé correspondent au producteur Event. Forum déclare sa propre queue medilink.forum.health-events.v1. Vérification statique uniquement, sans déploiement ni modification de Forum. La présentation existante et son contenu n’ont pas servi aux essais. Les processus et les trois conteneurs de la pile de validation ont été arrêtés après les contrôles. Les volumes de présentation sont conservés.

## 12. Stratégie de publication

| Référence examinée | Commit | Contenu et écart |
|---|---|---|
| feature/event-volunteer | 7535a64 | Ancêtre du parent local, 8 commits d’écart. Contient déjà le changement de port et le contrat de messagerie. Un commit d’avance sur origin/feature/event-volunteer. |
| integration/blood-donation-rabbitmq | 0de1d57 | Ancêtre du parent local, 7 commits d’écart. Apporte le consommateur et l’import de campagne. |
| integration/medilink-event-blood-user-gateway | 4525b33 | Même HEAD que la sauvegarde. Contient l’intégration User réelle, Feign et la Gateway. |
| integration/medilink-final-sync | 4525b33 + index de fusion | Réconcilie les serveurs et le config-repo. |
| origin/main | ec64465 | 8 commits propres contre 10 propres au parent local. Intègre config-repo, Eureka, Config et User. |

La PR d’intégration cible main. Pour la branche personnelle, partir de feature/event-volunteer et reporter les neuf chemins du seul module Event qui divergent de 4525b33. Cela reprend UserSummary, UserClient, UserDirectory, le logger Feign, le profil user-demo, le test et les supports Postman/README. La PR personnelle inclura aussi le commit local 7535a64 déjà en avance sur sa cible distante. Coordonner l’ordre de revue des deux PR qui se recouvrent sur Event.

## 13. Commandes pour la séance de publication

Blocs PowerShell préparés pour après accord, depuis ce worktree. Vérifier que les références distantes correspondent encore à main ec64465 et feature/event-volunteer fb8d9d1. Si elles ont avancé, réexaminer les différences avant publication.

~~~powershell
git ls-remote origin refs/heads/main refs/heads/feature/event-volunteer
git status
git rev-parse HEAD MERGE_HEAD
git diff --name-only --diff-filter=U
git diff --cached --check
git diff --check
git diff --cached --stat origin/main
git commit -m "merge: reconcile MediLink infrastructure and validate real User integration"
git push -u origin integration/medilink-final-sync
Start-Process 'https://github.com/NourMzoughi/MediLink/compare/main...integration/medilink-final-sync?expand=1'
~~~

La comparaison GitHub ouvre la préparation de la PR vers main. Ajouter un lien vers ce rapport et soumettre à la revue. Après le commit de fusion, le bloc suivant prépare la PR personnelle depuis ce même worktree. Vérifier les neuf chemins avant le commit.

~~~powershell
git switch -c port/event-user-openfeign feature/event-volunteer
$paths = @(git diff --name-only feature/event-volunteer 4525b33 -- event-volunteer-service)
$paths
git restore --source=4525b33 --staged --worktree -- $paths
git diff --cached --name-status
git diff --cached --check
Push-Location event-volunteer-service
.\mvnw.cmd -B package
$buildExit = $LASTEXITCODE
Pop-Location
if ($buildExit -ne 0) { throw 'Build Event en échec' }
git commit -m "feat(event): align OpenFeign with real User status and correlate HTTP calls"
git diff --stat origin/feature/event-volunteer...HEAD
git push -u origin port/event-user-openfeign
Start-Process 'https://github.com/NourMzoughi/MediLink/compare/feature/event-volunteer...port/event-user-openfeign?expand=1'
git switch integration/medilink-final-sync
~~~

La seconde comparaison cible feature/event-volunteer. Les deux pushes visent uniquement les branches de proposition.
