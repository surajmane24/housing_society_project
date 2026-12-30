# Packs the jar that "mvn package" built; nothing is built here. Context: backend/target
FROM eclipse-temurin:21.0.13.1_2-jre
RUN useradd --system --uid 10001 --no-create-home hsp
WORKDIR /app
COPY hsp-backend-*.jar hsp-backend.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/hsp-backend.jar"]
