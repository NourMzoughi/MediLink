# Build:  mvn clean package -DskipTests   then   docker build -t medilink/api-gateway .
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
