<div align="center">

# Spell It

**~ 너의 주문이 들려 ~**

마이크에 대고 주문을 외워 싸우는 1:1 실시간 마법 대전 웹 게임

![홈 화면](docs/images/home.jpg)

</div>

## 소개

카드를 골라 덱을 짜고, 상대와 매칭되면 카드에 적힌 주문을 **직접 소리 내어** 외웁니다.
음성 인식 결과가 주문과 얼마나 일치하는지에 따라 데미지가 결정됩니다.

2023년 SSAFY 8기 특화 프로젝트(D201)로 개발했으며, 현재는 라즈베리파이에서 Docker로 운영할 수 있도록 정비했습니다.

## 게임 흐름

| 1. 매칭 | 2. 선공/후공 |
|:---:|:---:|
| ![매칭](docs/images/versus.jpg) | ![동전 던지기](docs/images/coin.jpg) |
| 퀵 스타트 또는 친구 대전으로 상대와 연결 | 동전 던지기로 순서 결정 |

| 3. 준비 | 4. 공격 |
|:---:|:---:|
| ![준비](docs/images/ready.jpg) | ![공격](docs/images/attack.jpg) |
| 코스트 안에서 이번 턴에 쓸 카드 선택 | 제한 시간 안에 주문 영창, 맞게 읽은 글자는 속성 색으로 표시 |

| 5. 콤보 | 6. 방어 |
|:---:|:---:|
| ![콤보](docs/images/combo.jpg) | ![방어](docs/images/defense.jpg) |
| 평균 정확도 50% 이상이면 추가타 기회 | 스페이스바(휴대폰은 화면) 연타 또는 마이크 불기 미니게임 |

| 7. 정산 | 8. 결과 |
|:---:|:---:|
| ![정산](docs/images/settle.jpg) | ![결과](docs/images/result.jpg) |
| 양쪽의 공격이 3D 이펙트와 함께 적용 | 한쪽의 체력이 0이 될 때까지 반복 후 경험치 획득 |

- **음성 채팅:** 대전 화면 오른쪽 아래에서 켭니다. 두 사람 모두 켜면 내 목소리는 **내 공격 차례에만** 상대에게 들립니다.
- **중도 이탈:** 대전 중에 나가거나 연결이 끊기면 나간 쪽은 패배, 남은 쪽은 승리로 기록됩니다. 카드를 고르지 않는 등 3분 넘게 상대를 기다리게 해도 나간 것으로 처리됩니다.

## 대전할 수 있는 기기

- **PC, 태블릿, 휴대폰**에서 대전할 수 있습니다. 창이나 화면이 작으면 PC 화면을 비율대로 줄여 보여 줍니다.
- 휴대폰과 태블릿은 **가로 화면**에서만 대전합니다. 세로로 들고 있으면 돌려 달라고 안내합니다.
- 주문 영창에 음성 인식이 필요하므로 PC와 Android는 **Chrome**, iPhone과 iPad는 **Safari**(Siri 또는 받아쓰기 켜기)를 권장합니다. 카카오톡 같은 앱 안에서 열었거나 음성 인식이 없는 브라우저면 매칭 전에 알려 줍니다.
- 음성 채팅은 PC에서만 켤 수 있습니다.

## 그 밖의 화면

| 덱 설정 | 캐릭터 선택 |
|:---:|:---:|
| ![덱 설정](docs/images/deck.jpg) | ![캐릭터 선택](docs/images/character.jpg) |

| 마이페이지 | 친구 |
|:---:|:---:|
| ![마이페이지](docs/images/profile.jpg) | ![친구](docs/images/friends.jpg) |

## 기술 스택

| 영역 | 사용 기술 |
|---|---|
| 프론트엔드 | React 19, TypeScript, Vite, Redux Toolkit, three.js (React Three Fiber, three.quarks), Web Speech API |
| 백엔드 | Java 25, Spring Boot 4.2, Spring Security + JWT, Spring Data JPA, WebSocket |
| 데이터베이스 | MariaDB |
| 음성 감정 분석 | Python 3.14, Flask, ONNX Runtime (DenseNet121) |
| 음성 채팅 | WebRTC, coturn |
| 인프라 | Docker Compose, nginx, GitHub Actions, GHCR, Raspberry Pi (이미지는 arm64, amd64 지원) |

## 구조

```mermaid
flowchart LR
    U[브라우저] -->|HTTPS| P[Nginx Proxy Manager]
    subgraph Pi[Raspberry Pi]
        P -->|:18080| F[frontend<br/>nginx + React]
        F -->|/api, /api/socket| B[backend<br/>Spring Boot]
        B --> D[(MariaDB)]
        F -->|/ai/voicetest| A[ai<br/>감정 분석]
        T[turn<br/>coturn]
    end
    U <-->|음성 채팅<br/>UDP 3478| T
```

```text
.
├── frontend/   React 클라이언트
├── backend/    Spring Boot API, 게임 소켓 서버
├── ai/         음성 감정 분석 서버, 학습 노트북과 결과
├── deploy/     운영용 Docker Compose, 배포 스크립트
├── docs/       README 이미지
└── exec/       2023년 프로젝트 산출물 (당시 배포 문서, 시연 시나리오)
```

## AI 모델

콤보 턴에 5초 동안 외친 목소리에서 **분노**가 감지되면 추가 데미지를 주기 위한 음성 감정 분석 모델입니다.

| 항목 | 내용 |
|---|---|
| 구조 | DenseNet121, `angry` / `neutral` / `sad` / `happy` 4종 분류 |
| 입력 | 녹음(WAV)을 멜 스펙트로그램 그림으로 바꾼 224×224 이미지 |
| 출력 | 판정한 감정과 분노 확률(0~1) |
| 학습 데이터 | AI Hub 한국어 감정 음성 약 2,200개 (모델 저장소 설명 기준) |
| 출처 | [cloor/Speech-Emotion-Recognition-ROS](https://github.com/cloor/Speech-Emotion-Recognition-ROS) |
| 라이선스 | **명시되어 있지 않음.** 계속 사용하려면 작성자의 허락을 받는 것을 권장 |

- 라이선스가 없어 가중치 파일은 이 저장소와 Docker 이미지에 넣지 않습니다. 감정 분석 서버가 처음 시작할 때 원본 저장소에서 약 28MB를 한 번 받아 SHA-256을 확인하고 볼륨에 보관합니다.
- 가중치를 받지 못하거나 서버가 꺼져 있으면 추가 데미지 없이 게임이 진행됩니다.
- **정확도는 높지 않습니다.** 제작 당시 별도 녹음 88개에서 40%, 영어 연기 음성(CREMA-D) 400개에서 29%였습니다(무작위 25%). 재미 요소로만 사용합니다.
- 모델이 음량을 구분하지 못하므로, 일정 크기 이상의 소리가 0.5초 넘게 있을 때만 분석합니다.
- 녹음은 메모리에서만 처리하고 저장하지 않습니다.

자세한 내용은 [ai/README.md](ai/README.md)에 있습니다.

## 로컬 실행

**필요 환경:** JDK 25, Node.js 24, Docker

운영과 같은 구성을 로컬에서 그대로 띄웁니다.

```bash
# 1. 백엔드 이미지
cd backend
./gradlew bootJar
docker build -t ghcr.io/rigizer/spell-it-backend:local .
cd ..
```

```bash
# 2. 프론트 이미지
cd frontend
npm ci && npm run build
docker build -t ghcr.io/rigizer/spell-it-frontend:local .
cd ..
```

```bash
# 3. 감정 분석 이미지 (선택, 없으면 추가 데미지 없이 진행)
docker build -t ghcr.io/rigizer/spell-it-ai:local ai
```

```bash
# 4. 실행 (http://localhost:18080)
bash deploy/deploy.sh local
```

`localhost`에서는 HTTPS 없이도 마이크를 쓸 수 있습니다. 대전하려면 브라우저 두 개(또는 시크릿 창)로 각각 다른 계정에 로그인하세요.

종료할 때는 `docker compose -f deploy/compose.yml down`을 실행합니다.

### 백엔드 환경변수

| 이름 | 필수 | 설명 |
|---|:---:|---|
| `DB_USERNAME`, `DB_PASSWORD` | O | MariaDB 계정 |
| `JWT_SECRET` | O | Base64 문자열, 디코딩 시 64바이트 이상 |
| `DB_URL` | | JDBC 주소 (기본값: `localhost:3306/spellit`) |
| `TURN_SECRET` | | 음성 채팅 중계 서버와 같은 비밀값. 비우면 음성 채팅 꺼짐 |
| `TURN_HOST`, `TURN_PORT` | | 중계 서버 주소. 호스트를 비우면 접속한 사이트와 같은 호스트 (기본 포트: `3478`) |
| `CORS_ALLOWED_ORIGIN` | | 기본값 `http://localhost:3000` |
| `SWAGGER_ENABLED` | | `true`로 켜면 `/api/swagger-ui.html`에서 API 문서를 볼 수 있음. 로컬 개발용 (기본값: `false`) |

### 프론트 환경변수 (빌드 시점에 적용)

| 이름 | 설명 |
|---|---|
| `REACT_APP_VOICE_API_URL` | 감정 분석 서버 주소. 운영 빌드의 기본값은 `frontend/.env.production`의 `/ai`(nginx가 감정 분석 서버로 전달). 비우면 콤보 보너스 없이 진행 |

## 배포

`main`에 머지하면 GitHub Actions가 테스트 → amd64/arm64 공용 이미지 빌드 → GHCR 푸시 → SSH 배포를 수행합니다.
이미지는 빌드할 때마다 최신 베이스 이미지로 만들므로, 코드 변경 없이 OS 보안 업데이트만 반영하려면 Actions에서 워크플로를 직접 실행하면 됩니다.
컨테이너는 필요한 권한만 남기고 실행합니다(DB를 뺀 나머지는 읽기 전용 파일 시스템).
서버의 `~/Desktop/docker/spell-it`에 배포되며, 헬스체크에 실패하면 이전 버전으로 되돌립니다.
서버는 64비트 arm64와 amd64를 모두 지원하며, Docker가 CPU에 맞는 이미지를 받습니다.
배포하는 동안 진행 중이던 대전은 끊기지만, 백엔드를 먼저 정상 종료하므로 전적에는 기록되지 않습니다.
감정 분석 서버는 게임이 정상으로 뜬 뒤에 따로 갱신하고, 실패해도 배포는 성공으로 처리합니다.

**Actions secrets**

| 이름 | 설명 |
|---|---|
| `SSH_HOST`, `SSH_PORT`, `SSH_USER` | 접속 정보 |
| `SSH_PRIVATE_KEY` | 배포 전용 개인키 |
| `SSH_KNOWN_HOSTS` | 서버 호스트 키 |

DB 비밀번호와 JWT 키는 첫 배포 때 서버의 `.env`에 자동 생성됩니다. `.env`를 지우면 기존 DB에 접속할 수 없으니 주의하세요.
포트를 바꾸려면 `.env`의 `HOST_PORT`를 수정합니다.

**리버스 프록시:** 마이크는 HTTPS에서만 동작하므로 SSL이 필요하고, 웹소켓 지원을 켜야 합니다.
접속자 주소는 사설 주소(내부망, 도커)의 프록시가 넘긴 `X-Real-IP`만 믿고 요청 제한에 사용합니다. Nginx Proxy Manager는 기본 설정 그대로 두면 됩니다.
다른 프록시를 쓴다면 이 헤더를 실제 접속자 주소로 덮어쓰게 설정하고, `HOST_PORT`(18080)는 공유기에서 외부로 열지 마세요.

### 음성 채팅

대전 중인 두 사람의 목소리를 중계 서버(coturn)가 이어 줍니다. 서로 직접 연결하지 않으므로 상대에게 IP가 드러나지 않습니다.

**공유기에서 한 번만 설정하세요:** 외부 포트 **UDP 3478**을 이 서버의 내부 IP, 포트 3478로 포트포워딩합니다.
UDP가 막힌 네트워크의 사용자까지 받으려면 **TCP 3478**도 같은 방법으로 추가합니다.
리버스 프록시(Nginx Proxy Manager) 설정은 바꿀 필요가 없습니다. 포트를 열지 않으면 음성 채팅만 연결되지 않고 게임은 그대로 진행됩니다.

- 데스크톱 브라우저를 우선으로 만들었습니다.
- 비밀값(`TURN_SECRET`)은 배포할 때 서버의 `.env`에 자동으로 추가됩니다.
- 중계 서버를 시작하지 못하면 배포 로그에 경고를 남기고, 음성 채팅만 끈 채 배포를 마칩니다.
- 중계 서버는 자기 자신 외의 주소로는 연결해 주지 않아, 다른 컨테이너나 내부망으로 가는 통로가 되지 않습니다.

서버의 `.env`를 고친 뒤 GitHub Actions에서 배포를 다시 실행하면 반영됩니다.

| 이름 | 설명 |
|---|---|
| `TURN_SECRET` | `TURN_SECRET=`처럼 값을 비우면 음성 채팅이 꺼집니다. 다시 켜려면 줄을 지웁니다 (새 값이 만들어짐) |
| `TURN_PORT` | 기본값 `3478`. 바꾸면 공유기의 외부 포트와 내부 포트도 같은 값으로 바꿉니다 |
| `TURN_HOST` | 음성 채팅만 다른 주소로 접속하게 할 때 지정 |
| `TURN_NET` | 중계 서버 전용 네트워크의 앞 세 자리. 기본값 `10.213.178`, 기존 네트워크와 겹칠 때 변경 |

## 알려진 제약

- 음성 인식은 Web Speech API를 지원하는 Chrome 사용을 권장합니다.
- 음성 감정 분석은 정확도가 낮아 화난 목소리가 아니어도 추가 데미지가 나오거나, 화를 내도 나오지 않을 수 있습니다.
- 상대의 네트워크가 갑자기 끊기면 남은 플레이어는 1분 정도 지나서 승리 처리될 수 있습니다. 창을 닫거나 나간 경우에는 바로 처리됩니다.

## 팀

| 이름 | GitHub |
|---|---|
| 강인주 | [@gij452](https://github.com/gij452) |
| 박소현 | [@foresec](https://github.com/foresec) |
| 이경창 | [@leekyungchang](https://github.com/leekyungchang) |
| 이재완 | [@jwlee-stack](https://github.com/jwlee-stack) |
| 이주찬 | [@Bigdog93](https://github.com/Bigdog93) |
| 이채은 | [@chaeni511](https://github.com/chaeni511) |
