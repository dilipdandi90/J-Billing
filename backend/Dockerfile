# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---------- Run stage ----------
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/jbilling-backend-*.jar app.jar

# Database folder: the file database is used when DATABASE_URL is not set.
# To keep data across restarts, attach a persistent disk and set DB_DIR to its mount path.
RUN mkdir -p /app/database
ENV DB_DIR=/app/database

# Render sets PORT; keep memory small enough for 512 MB instances
ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
