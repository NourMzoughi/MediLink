# Build:  mvn clean package -DskipTests   then   docker build -t medilink/medical-record-service .
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8086
ENTRYPOINT ["java", "-jar", "app.jar"]
