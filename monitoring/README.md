# MAJU 모니터링 (MAJU-182)

DB·Ollama가 있는 Windows PC에서 Prometheus와 Grafana를 띄워, 아래 세 곳의 지표를 한 화면에서 본다.

| 대상 | 어디서 읽나 | 무엇을 보나 |
|---|---|---|
| 백엔드(EC2) | `<EC2 Tailscale 이름>:8081/actuator/prometheus` | API별 요청 수·응답 시간·오류, LLM 호출 시간, DB 연결 풀, JVM |
| 이 PC | windows_exporter `:9182` | CPU·메모리, Ollama 프로세스 사용량 |
| PostgreSQL | postgres_exporter `:9187` | 연결 수, 트랜잭션 |

Ollama는 자체 지표 주소가 없어서, LLM 응답 시간은 백엔드(Spring AI)가 잰 값으로 본다.
Prometheus(9090)·Grafana(3000)는 인증 없이 열리는 부분이 있어 이 PC(127.0.0.1)에서만 연다.
Grafana만 Tailscale 사설망에 공유해 다른 컴퓨터에서 본다(6번).

## 1. EC2: 8081을 Tailscale 안에만 공유 (한 번만)

백엔드 컨테이너는 8081을 EC2 안(127.0.0.1)에만 연다(cd.yml). 이를 사설망에만 공유한다.

```bash
sudo tailscale serve --bg --tcp 8081 tcp://127.0.0.1:8081
tailscale serve status   # 8081이 보이면 된다
```

`tailscale funnel`은 인터넷에 공개하는 명령이므로 쓰지 않는다.

## 2. PC: windows_exporter 설치 (한 번만)

[windows_exporter 릴리스](https://github.com/prometheus-community/windows_exporter/releases)에서 `amd64.msi`를 받아,
관리자 PowerShell에서 Ollama 프로세스 수집을 켜고 설치한다.

받은 폴더에서 한 줄씩 실행한다(0.32.2에서 확인). 줄이 끊기지 않게 값을 변수에 나눠 담는다.

```powershell
$msi = (Resolve-Path "windows_exporter-<버전>-amd64.msi").Path
$col = 'ENABLED_COLLECTORS="cpu,logical_disk,memory,net,os,process,system"'
$flag = 'EXTRA_FLAGS="--collector.process.include=ollama.*"'
Start-Process msiexec.exe -Wait -ArgumentList @("/i", $msi, "/qn", $col, $flag)
Get-Service windows_exporter
```

- `Running`이면 된다. `http://localhost:9182/metrics`에서 `process="ollama"` 줄이 보이면 Ollama 수집도 켜진 것이다.
- `cs` 수집기는 최근 버전에서 없어져, 목록에 넣으면 서비스가 켜지지 않는다(Stopped).
- 다시 설치하려면 먼저 지운다: `Start-Process msiexec.exe -Wait -ArgumentList @("/x", $msi, "/qn")`

## 3. PC: DB 읽기 전용 모니터링 계정 (한 번만)

postgres_exporter는 운영 계정이 아니라 통계만 읽는 계정으로 접속한다. DB에 아래를 직접 실행한다.

```sql
CREATE ROLE maju_monitor LOGIN PASSWORD '<비밀번호>';
GRANT pg_monitor TO maju_monitor;
```

## 4. PC: 설정 파일 만들기

monitoring 폴더에서:

```powershell
copy .env.example .env
copy prometheus\targets\backend.yml.example prometheus\targets\backend.yml
```

- `.env`: Grafana 관리자 비밀번호, 모니터링 계정 비밀번호를 채운다. DB 이름이나 포트가 다르면 `PG_EXPORTER_URI`도 고친다.
- `backend.yml`: EC2의 Tailscale 이름(MagicDNS) 또는 100.x 주소를 적는다.
- 두 파일은 git에 올리지 않는다(공개 저장소).

## 5. 실행

```powershell
docker compose up -d
```

- Prometheus `http://localhost:9090/targets`: maju-back·windows·postgres·prometheus가 모두 UP인지 본다.
- Grafana `http://localhost:3000`: admin / `.env`의 비밀번호로 로그인 → MAJU 폴더 → "MAJU 서버 상태".

## 안 될 때

| 증상 | 확인 |
|---|---|
| maju-back DOWN | EC2에서 `curl -s localhost:8081/actuator/health`, `tailscale serve status`. PC에서 `curl http://<EC2 이름>:8081/actuator/health` |
| SSH 접속에서 `docker compose up` 때 `error getting credentials ... logon session does not exist` | SSH 세션은 Windows 자격 증명 관리자를 못 쓴다. 공개 이미지는 아래처럼 받은 뒤 원래 설정으로 `docker compose up -d` |
| windows DOWN | `localhost:9182/metrics`가 열리는지, Windows 방화벽이 9182를 막는지 |
| postgres DOWN | `.env`의 주소·계정, DB 컨테이너가 5432를 이 PC에 열었는지 |
| LLM 패널이 비어 있음 | 채팅을 한 번 보낸 뒤 `/actuator/prometheus`에서 `gen_ai` 지표 이름을 확인하고 대시보드 식을 맞춘다 |

## 6. 다른 컴퓨터(Mac)에서 Grafana 보기

Grafana는 이 PC(127.0.0.1)에만 열려 있다. 관리자 PowerShell에서 Tailscale 사설망에만 공유한다.

```powershell
tailscale serve --bg --tcp 3000 tcp://127.0.0.1:3000
tailscale serve status
```

같은 Tailscale에 있는 컴퓨터에서 `http://<이 PC의 Tailscale 이름>:3000`으로 연다.
사설망의 다른 사람도 주소를 알면 로그인 화면까지는 보이므로 Grafana 비밀번호는 길게 정한다.
Prometheus(9090)는 공유하지 않는다(인증 없음).

SSH에서 이미지 받기(한 줄씩, 2026-12-23 확인). 로그인 정보가 하나도 없으면 Docker가 자격 증명 관리자를 다시 찾으므로 가짜 항목을 하나 둔다.

```powershell
$env:DOCKER_CONFIG = "$HOME\.docker-nocreds"
New-Item -ItemType Directory -Force $env:DOCKER_CONFIG | Out-Null
Set-Content -Encoding ascii "$env:DOCKER_CONFIG\config.json" '{"auths":{"dummy.invalid":{}}}'
docker pull grafana/grafana:12.1.0
docker pull prom/prometheus:v3.5.0
docker pull prometheuscommunity/postgres-exporter:v0.17.1
Remove-Item Env:DOCKER_CONFIG
docker compose up -d
```

이 설정에서는 `docker compose`를 찾지 못하므로 `pull`까지만 하고 원래 설정으로 돌아와 실행한다.

멈추기: `docker compose down` (지표 기록은 볼륨에 남는다. 지우려면 `down -v`)
