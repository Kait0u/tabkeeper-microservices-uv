FROM amazoncorretto:25-alpine
LABEL authors="kaito"

WORKDIR /app

COPY infra/config-server/build/libs/*.jar app.jar

EXPOSE 8888

ENTRYPOINT ["java", "-jar", "app.jar"]