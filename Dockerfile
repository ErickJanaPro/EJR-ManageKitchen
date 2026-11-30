# syntax=docker/dockerfile:1

# ---------- Étape 1 : compilation (JDK + Gradle wrapper) ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# Fichiers de build d'abord : le téléchargement de Gradle et des dépendances
# est mis en cache tant qu'ils ne changent pas
COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY app/build.gradle.kts ./app/
RUN chmod +x gradlew && ./gradlew --no-daemon :app:dependencies > /dev/null

# Puis le code source (les tests sont lancés par la CI, pas ici)
COPY app/src ./app/src
RUN ./gradlew --no-daemon :app:bootJar -x test \
 && cp "$(ls app/build/libs/*.jar | grep -v plain)" /workspace/app.jar

# ---------- Étape 2 : exécution (JRE seul, image plus légère) ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 1001 appuser
COPY --from=build /workspace/app.jar app.jar
USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]