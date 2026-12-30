FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY flood-engine flood-engine
COPY flood-common flood-common
COPY flood-pojo flood-pojo
COPY flood-server flood-server
COPY flood-model-service flood-model-service
COPY results results
RUN mvn -B -ntp package -DskipTests

FROM build AS tests
ENTRYPOINT ["sh", "-ec", "export QINGHE_MODEL_TOKEN=$(cat /keys/model) QINGHE_DB_PASSWORD=$(cat /appkeys/db) QINGHE_JWT_SECRET=$(cat /appkeys/jwt); exec mvn -B -ntp test '-Dtest=*Test,*IT' -Dsurefire.failIfNoSpecifiedTests=false -Dfile.encoding=UTF-8"]

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
ENV TZ=Asia/Shanghai

FROM runtime AS model
COPY --from=build /app/flood-model-service/target/flood-model-service-*.jar model.jar
ENTRYPOINT ["sh","-ec","export QINGHE_MODEL_TOKEN=$(cat /keys/model); exec java -jar model.jar"]

FROM runtime AS server
COPY --from=build /app/flood-server/target/flood-server-*.jar server.jar
ENTRYPOINT ["sh","-ec","export QINGHE_MODEL_TOKEN=$(cat /keys/model) QINGHE_DB_PASSWORD=$(cat /appkeys/db) QINGHE_JWT_SECRET=$(cat /appkeys/jwt); exec java -jar server.jar"]

FROM node:24-alpine AS ui
WORKDIR /app
COPY flood-web/package*.json ./
RUN npm ci --no-audit --no-fund
COPY flood-web/ ./
RUN npm run build

FROM nginx:stable-alpine AS web
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=ui /app/dist/ /usr/share/nginx/html/
