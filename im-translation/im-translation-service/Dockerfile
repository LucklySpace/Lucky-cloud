FROM eclipse-temurin:21-jre
WORKDIR /app
ARG JAR_FILE=target/im-translation-service.jar
COPY ${JAR_FILE} app.jar
EXPOSE 18094
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
