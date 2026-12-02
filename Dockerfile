# Build stage
FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn -B package -DskipTests \
 && mvn -B dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib

# Runtime stage — JRE only, no full JDK
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build /app/target/poo-acme-voting-*.jar app.jar
COPY --from=build /app/target/lib lib
USER appuser
# padrão: painel web na porta 8080; para o modo arquivo use `docker run ... input.txt output.txt`
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "app.jar:lib/*", "com.acme.voting.app.Main"]
CMD ["--web"]
