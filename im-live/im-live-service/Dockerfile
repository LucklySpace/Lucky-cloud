# 使用官方 JRE 21 镜像作为基础镜像，保持与其它应用服务一致
FROM eclipse-temurin:21-jre

# 设置工作目录
WORKDIR /app

# 设置时区
ENV TZ=Asia/Kuala_Lumpur
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# JVM 配置（可通过环境变量覆盖）
ENV JAVA_OPTS=""

# 复制 jar 文件到容器中
COPY target/*.jar app.jar

# 暴露端口
EXPOSE 19100

# 运行应用程序
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
