FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src

RUN mvn -pl backend -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /workspace/backend/target/backend-0.1.0-SNAPSHOT.jar /app/flaggrid-backend.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/flaggrid-backend.jar"]
