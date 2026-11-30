# ── Etapa de build: compila el jar y lo separa en capas ──
FROM eclipse-temurin:21.0.13.1_2-jdk AS build
WORKDIR /app

# Solo wrapper + pom primero: la capa de dependencias se reutiliza mientras el pom no cambie
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Los tests corren en el pipeline CI/CD, no dentro de la imagen
COPY src/ src/
RUN ./mvnw package -DskipTests -B \
 && cp target/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# ── Etapa de runtime: solo JRE (Alpine), sin Maven ni código fuente ──
FROM eclipse-temurin:21.0.13.1_2-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S -G app app

# Capas ordenadas de la que menos cambia a la que más: un cambio de código solo reemplaza la última
COPY --from=build /app/extracted/dependencies/ ./
COPY --from=build /app/extracted/spring-boot-loader/ ./
COPY --from=build /app/extracted/snapshot-dependencies/ ./
COPY --from=build /app/extracted/application/ ./

# Usuario sin privilegios; los archivos quedan de root y la app no puede modificarlos
USER app
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=90s --retries=3 \
  CMD wget -qO /dev/null http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
