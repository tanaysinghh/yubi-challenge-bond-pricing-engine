FROM eclipse-temurin:21.0.13.1_2-jdk-noble@sha256:43151467884a80872f6b3683c08969a8d07188ce3d0c357da52bb7e931c350c1 AS build
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip=6.0-28ubuntu4 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
COPY tests/ tests/
COPY data/ data/
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp clean verify \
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
