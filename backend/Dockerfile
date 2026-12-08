# Build stage
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /workspace

COPY pom.xml .
COPY draftflow-core/pom.xml draftflow-core/pom.xml
COPY draftflow-storage/pom.xml draftflow-storage/pom.xml
COPY draftflow-rag/pom.xml draftflow-rag/pom.xml
COPY draftflow-agents/pom.xml draftflow-agents/pom.xml
COPY draftflow-publishers/pom.xml draftflow-publishers/pom.xml
COPY draftflow-app/pom.xml draftflow-app/pom.xml

RUN mvn -B -q dependency:go-offline

COPY draftflow-core/src draftflow-core/src
COPY draftflow-storage/src draftflow-storage/src
COPY draftflow-rag/src draftflow-rag/src
COPY draftflow-agents/src draftflow-agents/src
COPY draftflow-publishers/src draftflow-publishers/src
COPY draftflow-app/src draftflow-app/src

RUN mvn -B -DskipTests package

# Runtime stage tuned for Render 512MB free tier
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S draftflow && adduser -S draftflow -G draftflow
USER draftflow

COPY --from=build /workspace/draftflow-app/target/draftflow-app-*.jar app.jar

EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
