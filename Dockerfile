FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN mvn -B -DskipTests package

FROM mcr.microsoft.com/playwright/java:v1.59.0-noble
WORKDIR /opt/xenotools
COPY --from=build /workspace/xenotools-app/target/xenotools.jar /opt/xenotools/xenotools.jar
RUN mkdir -p /var/lib/xenotools
ENV XENOTOOLS_DATA_DIR=/var/lib/xenotools
ENV XENOTOOLS_HTTP_HOST=0.0.0.0
EXPOSE 8080
VOLUME ["/var/lib/xenotools"]
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "/opt/xenotools/xenotools.jar"]
CMD ["serve"]
