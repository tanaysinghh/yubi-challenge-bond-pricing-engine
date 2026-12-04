ARG UI=off

FROM node:24.23.0-alpine@sha256:da569d43a16b0fb87cfd57abdbf55e8bf7175a19683ebca4328bbddb68061a4c AS ui-on
WORKDIR /ui
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM scratch AS ui-off
WORKDIR /ui/dist

FROM ui-${UI} AS ui

FROM maven:3.9.16-eclipse-temurin-21-alpine@sha256:308cba8b638ed7e4658cea3f8399066219466211c805f6d5728c3c9c7614661b AS build
WORKDIR /workspace
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src/ src/
COPY --from=ui /ui/dist/ src/main/resources/static/
COPY tests/ tests/
COPY data/ data/
RUN mvn -B -ntp clean verify \
    && cp target/bond-pricing-engine-0.1.0.jar /workspace/app.jar

FROM eclipse-temurin:21.0.13.1_2-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
RUN addgroup -S -g 10001 bond \
    && adduser -S -D -H -u 10001 -G bond bond \
    && mkdir -p /app/out \
    && chown bond:bond /app/out
WORKDIR /app
COPY --from=build /workspace/app.jar /app/app.jar
COPY data/sample-bonds.csv data/sample-bonds.json /app/data/
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
CMD ["--spring.profiles.active=cli", "--input=data/sample-bonds.csv", "--output-dir=out"]
