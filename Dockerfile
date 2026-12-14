FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests -Djacoco.skip=true

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 visagtrm
COPY --from=build /app/target/visagtrm-*.jar visagtrm.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
RUN java -Djarmode=tools -jar visagtrm.jar extract --destination app \
 && rm visagtrm.jar \
 && cd app \
 && java -XX:ArchiveClassesAtExit=/app/app.jsa \
      -Dspring.context.exit=onRefresh \
      -Dspring.flyway.enabled=false \
      -Dspring.datasource.url=jdbc:postgresql://localhost:1/sin-base \
      -jar visagtrm.jar \
 && test -s /app/app.jsa
USER visagtrm
ENV BIND_ADDRESS=0.0.0.0 \
    PORT=8080
EXPOSE 8080
WORKDIR /app/app
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/app.jsa", "-jar", "visagtrm.jar"]
