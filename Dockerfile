# Multi-stage production Dockerfile for Locksyra (Java 25 + Spring Boot, tuned for 512 MB RAM)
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
EXPOSE 10000
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-Xms64m", "-Xmx192m", "-XX:MaxMetaspaceSize=112m", "-XX:ReservedCodeCacheSize=48m", "-XX:MaxDirectMemorySize=32m", "-Xss256k", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Djava.net.preferIPv4Stack=true", "-jar", "app.jar"]
