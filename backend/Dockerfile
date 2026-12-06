FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml maven-settings.xml ./
COPY src src
RUN mvn -q -B -s maven-settings.xml -DskipTests package || (sleep 10 && mvn -q -B -U -DskipTests package)

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --user-group jobradar
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER jobradar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-jar", "app.jar"]
