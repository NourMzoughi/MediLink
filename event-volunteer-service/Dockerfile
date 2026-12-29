FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
ENV SERVER_BIND_ADDRESS=0.0.0.0 CONFIG_IMPORT=optional:configserver:http://config-server:8888
ENV EUREKA_URL=http://eureka-server:8761/eureka/
ENV SPRING_RABBITMQ_HOST=rabbitmq
COPY --from=build /build/target/event-volunteer-service-*.jar /app/app.jar
USER 10001:10001
EXPOSE 8087
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
