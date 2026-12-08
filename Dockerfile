# Multi-stage production Dockerfile for Locksyra (Java 25 + Spring Boot)
FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN addgroup -S locksyra && adduser -S locksyra -G locksyra
COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p /app/vault-storage && chown -R locksyra:locksyra /app
USER locksyra
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
