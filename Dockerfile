# 1) 빌드 단계: JDK로 jar를 만든다. 테스트는 CI에서 따로 돌리므로 여기서는 건너뛴다.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /builder
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
# 깃에 실행 권한 없이 저장된 gradlew를 실행할 수 있게 한다
RUN chmod +x gradlew
COPY src ./src
# Gradle이 내려받은 라이브러리를 빌드 사이에 보관하는 공간(캐시)을 붙인다.
# 코드만 바뀐 다음 빌드는 라이브러리를 다시 받지 않아 빨라지고, 실패도 숨기지 않는다.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew bootJar -x test --no-daemon \
    && cp build/libs/*-SNAPSHOT.jar application.jar

# 2) 풀기 단계: jar 파일 하나를 자주 바뀌지 않는 라이브러리와 자주 바뀌는 코드로 나눈다.
#    나누지 않으면 코드 한 줄만 고쳐도 jar 전체가 바뀐 걸로 보여, 새 버전을 받을 때마다 통째로 다시 내려받는다.
FROM eclipse-temurin:21-jre-noble AS extract
WORKDIR /extract
COPY --from=build /builder/application.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# 3) 실행 단계: JRE만 있는 가벼운 이미지에 나눈 조각을 차례로 담는다
FROM eclipse-temurin:21-jre-noble
WORKDIR /app
# 관리자(root)로 실행하지 않도록 일반 사용자를 만든다
RUN useradd --create-home --uid 10001 maju && install -d -m 0700 -o maju /app/logs
COPY --from=extract /extract/extracted/dependencies/ ./
COPY --from=extract /extract/extracted/spring-boot-loader/ ./
COPY --from=extract /extract/extracted/snapshot-dependencies/ ./
COPY --from=extract /extract/extracted/application/ ./
USER maju
EXPOSE 8080
# 자바는 기본으로 메모리의 25%만 힙으로 써서, 남는 메모리가 있어도 부족해질 수 있다.
# 75%까지 쓰게 하고, 나머지는 자바의 힙 밖 메모리와 Docker·Tailscale 같은 다른 프로그램 몫으로 남긴다.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
