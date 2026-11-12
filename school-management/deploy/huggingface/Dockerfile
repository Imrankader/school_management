# Backend as ONE container running ONE JVM (the modular monolith), listening on port 7860.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY . .
RUN mvn -q -B -pl school-app -am package -DskipTests

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
 && (userdel -r ubuntu 2>/dev/null || true) && useradd -m -u 1000 user
WORKDIR /app
COPY --from=build /build/school-app/target/school-app-*.jar app.jar
COPY deploy/huggingface/start.sh /app/start.sh
RUN chmod +x /app/start.sh
USER user
# ONE JVM. The old values (-Xmx112m) were sized for eight JVMs and are far too small for this one.
# Locally the whole app served every read endpoint and the cross-module flows with a 256m heap
# (process ~330 MB); 320m leaves headroom. Re-verify on staging before changing.
ENV JAVA_TOOL_OPTIONS="-Xmx320m -Xms64m -Xss512k -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
# Do NOT set SPRING_MAIN_LAZY_INITIALIZATION: it would postpone schema validation of each module's database
# from startup to its first request, hiding a bad schema until a user hits it.
ENV SERVER_TOMCAT_THREADS_MAX=20
ENV SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=3
EXPOSE 7860
CMD ["/app/start.sh"]
