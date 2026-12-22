# jar는 Docker 밖에서 먼저 만든다(CI·CD는 Gradle 캐시로, 내 컴퓨터는 ./gradlew bootJar).
# Docker 안에서 만들면 GitHub Actions에서는 라이브러리 캐시가 매번 비어, Maven Central에서 전부 다시 받다가 429로 막힌다.

# 1) 풀기 단계: jar 파일 하나를 자주 바뀌지 않는 라이브러리와 자주 바뀌는 코드로 나눈다.
#    나누지 않으면 코드 한 줄만 고쳐도 jar 전체가 바뀐 걸로 보여, 새 버전을 받을 때마다 통째로 다시 내려받는다.
FROM eclipse-temurin:21-jre-noble AS extract
WORKDIR /extract
# 실행용 jar(-SNAPSHOT.jar)만 가져온다. 라이브러리가 빠진 -plain.jar는 이름이 달라 섞이지 않는다.
# jar가 없으면 여기서 "파일 없음"으로 바로 실패해, 빌드를 빼먹은 것을 알 수 있다.
COPY build/libs/*-SNAPSHOT.jar application.jar
# --launcher로 풀면 jar로 다시 묶지 않고 폴더(BOOT-INF/classes 등)로 풀려서, 아래에서 설정 파일 하나만 지울 수 있다.
RUN java -Djarmode=tools -jar application.jar extract --layers --launcher --destination extracted
# 내 컴퓨터에서 만든 jar에는 각자의 application.properties(비밀값 포함)가 들어갈 수 있어 이미지에서 뺀다.
# 설정은 실행할 때 --env-file로 넣는다. 예시 파일(.example)은 비밀값이 없어 그대로 둔다.
RUN rm -f extracted/application/BOOT-INF/classes/application.properties \
    extracted/application/BOOT-INF/classes/application-*.properties

# 2) 실행 단계: JRE만 있는 가벼운 이미지에 나눈 조각을 차례로 담는다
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
# 폴더로 풀어 담았으므로 jar 대신 Spring Boot 실행기(JarLauncher)로 시작한다.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
