FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
ENV EUREKA_URL=http://eureka-server:8761/eureka/
ENV SPRING_RABBITMQ_HOST=rabbitmq
RUN mkdir -p /app/uploads && chown 10001:10001 /app/uploads
COPY --from=build /build/target/medical-record-service-*.jar /app/app.jar
USER 10001:10001
EXPOSE 8086
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
