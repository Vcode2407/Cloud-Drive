FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN addgroup --system clouddrive && adduser --system --ingroup clouddrive clouddrive
COPY --from=build /workspace/target/clouddrive-0.0.1-SNAPSHOT.jar app.jar
USER clouddrive
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
