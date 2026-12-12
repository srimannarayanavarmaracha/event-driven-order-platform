FROM eclipse-temurin:21-jdk AS build
ARG MODULE=order-service
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY common-events/pom.xml common-events/pom.xml
COPY order-service/pom.xml order-service/pom.xml
COPY inventory-service/pom.xml inventory-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY common-events/src common-events/src
COPY ${MODULE}/src ${MODULE}/src
RUN chmod +x mvnw && ./mvnw -pl ${MODULE} -am package -DskipTests -B

FROM eclipse-temurin:21-jre
ARG MODULE=order-service
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --create-home app
COPY --from=build --chown=app:app /app/${MODULE}/target/*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
