# Stage 1: Build the application
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

# Download Maven dependencies
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Copy application source code
COPY src ./src

# Build the executable Spring Boot JAR
RUN mvn -B clean package

# Stage 2: Run the application
FROM eclipse-temurin:21-jre
WORKDIR /app

# Create a non-root application user
RUN groupadd --system spring && \
    useradd --system --gid spring spring

# Copy the executable JAR
COPY --from=build /app/target/*.jar app.jar

USER spring:spring

EXPOSE 9001
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "app.jar"]