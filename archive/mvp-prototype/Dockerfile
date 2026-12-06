FROM node:22-alpine AS web-build
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS java-build
WORKDIR /app
COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY backend/src ./src
COPY --from=web-build /web/dist ./src/main/resources/static
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=java-build /app/target/talos-server.jar /app/talos-server.jar
EXPOSE 8080
ENV TALOS_DATA_DIR=/app/data
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/talos-server.jar"]
