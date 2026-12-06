# Stage 1: Build Vue 3 Frontend
FROM node:22-alpine AS frontend-builder
WORKDIR /build/frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# Stage 2: Build Java 21 Maven Multi-Module Backend
FROM eclipse-temurin:21-jdk-alpine AS backend-builder
RUN apk add --no-cache maven
WORKDIR /build/backend
COPY backend/ ./
COPY --from=frontend-builder /build/frontend/dist ./app/src/main/resources/static
RUN mvn -B -DskipTests clean package

# Stage 3: Minimal Production Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S talos && adduser -S talos -G talos \
    && mkdir -p /app/storage && chown -R talos:talos /app
COPY --from=backend-builder /build/backend/app/target/talos-app-*.jar /app/talos-app.jar
USER talos
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseZGC", "-XX:+ZGenerational", "-jar", "/app/talos-app.jar"]
