FROM eclipse-temurin:17.0.17_10-jdk-jammy@sha256:73c73439d25b953b34e0065172ad8ce01bea5bc8fc25158f0eeecb4c06d14fed AS build
WORKDIR /build
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src/core/pom.xml src/core/pom.xml
COPY src/engine/pom.xml src/engine/pom.xml
COPY src/simulation/pom.xml src/simulation/pom.xml
COPY src/eval/pom.xml src/eval/pom.xml
COPY src/cli/pom.xml src/cli/pom.xml
RUN chmod +x mvnw && ./mvnw -B -q --no-transfer-progress dependency:go-offline
COPY src src
RUN ./mvnw -B -q --no-transfer-progress -o -DskipTests -T 1C package
FROM eclipse-temurin:17.0.17_10-jre-jammy@sha256:03c5b280ad53c041741552f231f5b65d97be39ca74fa4c7c1c9ace7f42cc3c9e
WORKDIR /app
RUN groupadd --gid 10001 yubi && useradd --uid 10001 --gid yubi --no-create-home yubi && mkdir out && chown yubi:yubi out
COPY --from=build /build/src/cli/target/cli-1.0.0.jar /app/valuation.jar
USER 10001:10001
ENTRYPOINT ["java","-Xms64m","-Xmx768m","-XX:+UseSerialGC","-Xshare:auto","-jar","/app/valuation.jar"]
CMD ["evaluate","--scale","demo"]
