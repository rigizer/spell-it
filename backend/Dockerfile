# 미리 빌드한 jar 만 담는 실행 전용 이미지 (jar 빌드: ./gradlew build)
FROM eclipse-temurin:25-jre

COPY --chmod=444 build/libs/spellit-0.0.1-SNAPSHOT.jar /app.jar

# 권한 없는 계정으로 실행한다. 쓰기가 필요한 곳은 /tmp 뿐이다
USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-Dfile.encoding=UTF-8", "-jar", "/app.jar"]
