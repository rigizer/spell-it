# 미리 빌드한 jar 만 담는 실행 전용 이미지 (jar 빌드: ./gradlew build)
FROM eclipse-temurin:25-jre

COPY build/libs/spellit-0.0.1-SNAPSHOT.jar /app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-Dfile.encoding=UTF-8", "-jar", "/app.jar"]
