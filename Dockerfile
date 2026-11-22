# Ein App-Container: Angular-Bundle wird ins Spring-Boot-JAR gepackt (NFR-ARC-4).
FROM node:24-bookworm-slim AS web
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN npm ci --ignore-scripts=false
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-25 AS app
WORKDIR /src/backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=web /src/frontend/dist /src/frontend/dist
RUN mvn -q -B -Pfrontend -DskipTests package && cp target/restaurant-cost-intelligence-*.jar /app.jar

FROM eclipse-temurin:25-jre
# OCR-Gegenprüfung für Scans und Fotos (FR-EXT-1)
RUN apt-get update && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-deu \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 1001 rci && mkdir -p /data/files && chown -R rci /data
USER rci
COPY --from=app /app.jar /app/app.jar
ENV RCI_BIND_ADDRESS=0.0.0.0 \
    RCI_FILES_ROOT=/data/files
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
