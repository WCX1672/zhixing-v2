# 单文件参数化镜像：10 个 Java 服务共用，构建时用 --build-arg SERVICE=<模块后缀>
# 例：docker build -f backend/Dockerfile --build-arg SERVICE=user -t zx-user ./backend
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY . .
ARG SERVICE=user
RUN mvn -B -DskipTests -pl zx-${SERVICE} -am package

FROM eclipse-temurin:21-jre
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/* \
 && groupadd --system zx \
 && useradd --system --gid zx --home-dir /app zx
WORKDIR /app
ARG SERVICE=user
COPY --from=build /build/zx-${SERVICE}/target/zx-${SERVICE}-2.0.0.jar app.jar
USER zx
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseG1GC -Djava.awt.headless=true -Duser.timezone=Asia/Shanghai"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]