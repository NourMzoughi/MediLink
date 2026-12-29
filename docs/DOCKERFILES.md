# Construction des images MediLink

Depuis la racine de la branche version-safe-sans-keycloak, avec Docker Desktop en mode Linux et BuildKit actif :

```powershell
docker buildx bake --check
docker buildx bake --load
```

Pour construire une seule image, par exemple MS5 :

```powershell
docker buildx bake --load medical-record-service
```

Chaque cible produit une image `medilink/<service>:local`. Bake construit les images et ne démarre aucun service.

| Service | Port du conteneur | Runtime |
|---|---:|---|
| eureka-server | 8761 | Java 17 |
| config-server | 8888 | Java 17 |
| api-gateway | 9000 | Java 17 |
| user-service | 8081 | Java 17 |
| appointment-service | 8090 | Node 22 |
| forum-service | 8084 | Java 17 |
| blood-donation-service | 8085 | Java 17 |
| medical-record-service | 8086 | Java 17 |
| event-volunteer-service | 8087 | Java 17 |
| billing-service | 8081 | Java 21 |

Pour une exécution en réseau Docker, utiliser les noms de services comme hôtes. Publier Billing sur un port hôte différent de User, par exemple `127.0.0.1:8088:8081`. Renseigner les connexions de chaque base, RabbitMQ et Config Server à l’exécution. Le fichier docker/docker-compose.yml existant ne démarre que PostgreSQL et RabbitMQ.

Pour MS5, définir SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD, SPRING_RABBITMQ_USERNAME, SPRING_RABBITMQ_PASSWORD et MEDILINK_DIRECTORY_KEY. Passer GROQ_API_KEY uniquement au démarrage. Monter un volume sur /app/uploads accessible en écriture à l’UID 10001.

Pour RDV, définir DB_HOST, DB_USER, DB_PASSWORD, DB_NAME, RABBITMQ_URL et USER_SERVICE_URL. Si plusieurs réseaux sont attachés, EUREKA_INSTANCE_IP_ADDRESS permet de sélectionner l’adresse annoncée.
