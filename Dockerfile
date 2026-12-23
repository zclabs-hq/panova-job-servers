FROM azul/zulu-openjdk-alpine:25-jre

LABEL maintainer="ZCLabs (https://panova.zclabs.dev)"
LABEL org.opencontainers.image.title="panova-job-server"
LABEL org.opencontainers.image.description="panova-job-server distributed job scheduler service"
LABEL org.opencontainers.image.licenses="GPL-3.0"

WORKDIR /app

COPY build/libs/*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV TZ=Asia/Shanghai

# 安装时区数据并创建固定 UID/GID (10001:10001) 的非 root 运行账号 panova，/app/panova-job-data/logs 存放调度中心运行日志，保持 app.jar 只读
RUN apk add --no-cache tzdata && \
    ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone && \
    addgroup -g 10001 -S panova && adduser -u 10001 -S panova -G panova && \
    mkdir -p /app/panova-job-data/logs && \
    chown -R panova:panova /app/panova-job-data && chown root:root /app/app.jar && chmod 444 /app/app.jar

USER panova

EXPOSE 8090

ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "app.jar"]
