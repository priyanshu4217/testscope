# The TestScope server with the dashboard inside it.
FROM node:24-alpine AS dashboard
WORKDIR /dashboard
COPY dashboard/package.json dashboard/package-lock.json ./
RUN npm ci
COPY dashboard/ ./
RUN npm run build && rm -rf dist/demo

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /server
COPY server/pom.xml ./
COPY server/src ./src
COPY --from=dashboard /dashboard/dist ./src/main/resources/static
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D testscope
USER testscope
COPY --from=server /server/target/testscope-server.jar /testscope-server.jar
EXPOSE 8080
HEALTHCHECK --start-period=40s CMD wget -qO- http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/testscope-server.jar"]
