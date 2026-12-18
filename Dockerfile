# syntax=docker/dockerfile:1
#
# Imagen de producción. Empaqueta el jar que Maven ya construyó y probó: no compila dentro de
# Docker, porque los tests necesitan Docker (Testcontainers) y lo que se despliega debe ser
# exactamente lo que pasó verify.
#
#   ./mvnw verify
#   docker build -t springboot-layered-starter .
#
# Dos etapas. La primera separa el jar en capas: las dependencias cambian poco y la aplicación
# cambia en cada commit, así que Docker reutiliza las capas de dependencias y una versión nueva
# solo sube unos cientos de KB. La segunda es la imagen final: solo el JRE, la aplicación y un
# usuario sin privilegios.
#
# Variables obligatorias al arrancar (ver README): SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME,
# SPRING_DATASOURCE_PASSWORD, APP_SECURITY_ISSUER_URI y APP_SECURITY_AUDIENCE.

FROM eclipse-temurin:25-jre AS layers
WORKDIR /build
COPY target/*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
# Sin privilegios: si alguien llegara a ejecutar código en la aplicación, no sería root
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=layers /build/extracted/dependencies/ ./
COPY --from=layers /build/extracted/spring-boot-loader/ ./
COPY --from=layers /build/extracted/snapshot-dependencies/ ./
COPY --from=layers /build/extracted/application/ ./
USER app
# 8080: el API. 8081: Actuator (sondas y métricas). El 8081 solo se abre a la red interna.
EXPOSE 8080 8081
# La JVM usa hasta el 75 % de la memoria del contenedor. Si se queda sin memoria, termina (y el
# orquestador la reinicia) en vez de seguir a medias. Más opciones: JAVA_TOOL_OPTIONS.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "application.jar"]
