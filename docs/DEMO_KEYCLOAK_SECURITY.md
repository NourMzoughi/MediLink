# Démonstration locale de sécurité — 5 minutes

Prérequis. Docker Desktop actif, Keycloak en cours d'exécution, Java 17, Python 3, sept JAR Maven construits. Depuis la racine, lancer le script isolé et attendre les contrôles.

```powershell
Set-Location C:\Users\user\Desktop\AWD\MediLink-Keycloak
python -u docs/run-keycloak-security.py --hold
```

Le script utilise PostgreSQL 15435, MySQL 13309, RabbitMQ 15675 et les ports habituels des applications. Les ressources sont réservées aux données fictives. Le mode hold affiche les IDs de démonstration et laisse les services actifs après les tests. Appuyer sur Entrée pour les arrêter. Les secrets Keycloak sont disponibles dans docker/keycloak/.env.

Importer les deux fichiers JSON dans Postman. Choisir OAuth 2.0 → Authorization Code (With PKCE), SHA-256, Client ID medilink-postman, Client Secret vide, Scope openid profile email. Décocher Authorize using browser. Callback https://oauth.pstmn.io/v1/callback. Auth URL http://localhost:8180/realms/medilink/protocol/openid-connect/auth et Access Token URL http://localhost:8180/realms/medilink/protocol/openid-connect/token.

Obtenir un token pour chaque compte nécessaire, remplir les variables locales adminToken, patientToken et volunteerToken. Consulter /internal/users/me sur localhost:8081 avec le token correspondant ou reprendre les IDs fictifs affichés par le script. Renseigner adminId, patientId et volunteerId. Ne pas exporter les valeurs locales.

| Temps | Démonstration | Résultat |
|---|---|---|
| 0:00 | Userinfo PATIENT | 200 |
| 0:45 | GET Gateway /api/events sans JWT | 401 |
| 1:00 | GET avec PATIENT | 200, uniquement PUBLISHED |
| 1:30 | POST Event avec PATIENT | 403 |
| 2:00 | POST Event avec ADMIN | 201 et contrôle Feign User |
| 2:30 | GET DRAFT PATIENT puis PATCH publication ADMIN | 403 puis 200 |
| 3:00 | Inscription PATIENT puis accès VOLUNTEER | 201 puis 403 |
| 3:30 | Mission ADMIN et candidature VOLUNTEER | 201 puis 201 |
| 4:00 | Campagnes Blood et discussions Forum après publication | Résultats contenant l'événement |
| 4:45 | GET direct http://localhost:8087/api/events sans token | 401 |

La console Keycloak reste sur http://localhost:8180/admin/master/console/. Eureka http://localhost:8761 et Config http://localhost:8888 sont indépendants de la Gateway. Les tests du script sont les validations automatiques, la collection permet le parcours interactif.
