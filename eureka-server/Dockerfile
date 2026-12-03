# Build:  mvn clean package -DskipTests   then   docker build -t medilink/eureka-server .
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "app.jar"]
