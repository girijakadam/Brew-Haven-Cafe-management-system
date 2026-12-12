# syntax=docker/dockerfile:1

# Stage 1: Build executable Spring Boot JAR with Maven and Java 17
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Download dependencies first for better layer caching
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline

# Copy application source (including src/main/resources/static) and build JAR
COPY src ./src
RUN mvn -B -ntp clean package -DskipTests

# Stage 2: Lightweight Java 17 runtime image
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /app/target/*.jar /app/app.jar
RUN chown -R appuser:appgroup /app

USER appuser

EXPOSE 8080

# Bind to 0.0.0.0 and listen on Render's PORT environment variable (default 8080)
ENTRYPOINT ["sh", "-c", "exec java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Dserver.port=${PORT:-8080} -Dserver.address=0.0.0.0 -jar /app/app.jar"]
