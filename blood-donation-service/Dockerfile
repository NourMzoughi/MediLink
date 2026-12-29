# Image Docker de blood-donation-service (même modèle que user-service / forum-service)
# Construction :  docker build -t medilink-blood-donation-service blood-donation-service
# Lancement    :  docker run -p 8085:8085 -e SECURITY_ENABLED=false medilink-blood-donation-service

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
# Les tests sont lancés par le pipeline CI (GitHub Actions) avant la construction de l'image
RUN mvn -q -B package -DskipTests

# ---------- run ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
# Utilisateur sans privilèges (pas de root dans le conteneur)
RUN useradd --system --uid 1001 medilink && mkdir -p /app/data && chown medilink /app/data
COPY --from=build /app/target/blood-donation-service-*.jar app.jar
USER medilink
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
