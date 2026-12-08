FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./
COPY suraksha-backend/pom.xml suraksha-backend/pom.xml
COPY suraksha-dashboard/pom.xml suraksha-dashboard/pom.xml

COPY suraksha-backend/src suraksha-backend/src

RUN mvn -B -pl suraksha-backend -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /workspace/suraksha-backend/target/suraksha-backend-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "/app/app.jar"]
