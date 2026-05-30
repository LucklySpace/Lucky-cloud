# ============================================================
# Lucky Cloud - Multi-stage Dockerfile for Spring Boot services
# ============================================================
# Build:  docker build --build-arg MODULE=im-gateway -t lucky-cloud/im-gateway .
# Run:    docker run -p 9191:9191 lucky-cloud/im-gateway
# ============================================================

# ---------- Stage 1: Build ----------
FROM eclipse-temurin:21-jdk-alpine AS builder

ARG MODULE

WORKDIR /build

COPY pom.xml ./
COPY im-framework/pom.xml im-framework/
COPY im-lbs/pom.xml       im-lbs/
COPY im-leaf/pom.xml      im-leaf/
COPY im-logging/pom.xml   im-logging/
COPY im-quartz/pom.xml    im-quartz/

COPY im-gateway/pom.xml   im-gateway/
COPY im-auth/pom.xml      im-auth/
COPY im-database/pom.xml  im-database/
COPY im-oss/pom.xml       im-oss/
COPY im-analysis/pom.xml  im-analysis/
COPY im-platform/pom.xml  im-platform/
COPY im-meet/pom.xml      im-meet/
COPY im-ai/pom.xml        im-ai/
COPY im-connect/pom.xml   im-connect/
COPY im-business/pom.xml  im-business/
COPY im-message/pom.xml   im-message/

RUN --mount=type=cache,target=/root/.m2 \
    apk add --no-cache maven && \
    mvn dependency:go-offline -pl ${MODULE} -am -B -q || true

COPY . .

RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -pl ${MODULE} -am -DskipTests -B -q && \
    cp $(find ${MODULE} -name "*.jar" -path "*/target/*" ! -name "*-sources.jar" ! -name "*-javadoc.jar" | head -1) /app/app.jar

# ---------- Stage 2: Runtime ----------
FROM eclipse-temurin:21-jre-alpine

LABEL maintainer="Lucky Cloud Team"
LABEL description="Lucky Cloud Microservice"

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata && \
    addgroup -S lucky && adduser -S lucky -G lucky

WORKDIR /app

COPY --from=builder /app/app.jar app.jar

RUN chown -R lucky:lucky /app
USER lucky

EXPOSE 8080

ENV JAVA_OPTS=""

ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS} -jar app.jar"]
