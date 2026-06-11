ARG SERVICE
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY auth-service auth-service
COPY product-service product-service
COPY cart-service cart-service
COPY order-service order-service
COPY inventory-service inventory-service
COPY payment-service payment-service
COPY notification-service notification-service
COPY api-gateway api-gateway
ARG SERVICE
RUN mvn -q -pl ${SERVICE} -am package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
ARG SERVICE
COPY --from=build /workspace/${SERVICE}/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
