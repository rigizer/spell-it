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
| 평균 정확도 50% 이상이면 추가타 기회 | 스페이스바 연타 또는 마이크 불기 미니게임 |

| 7. 정산 | 8. 결과 |
|:---:|:---:|
| ![정산](docs/images/settle.jpg) | ![결과](docs/images/result.jpg) |
| 양쪽의 공격이 3D 이펙트와 함께 적용 | 한쪽의 체력이 0이 될 때까지 반복 후 경험치 획득 |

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
| 음성 감정 분석 | Python, Flask, PyTorch (DenseNet121) |
| 인프라 | Docker Compose, nginx, GitHub Actions, GHCR, Raspberry Pi (arm64) |

## 구조

```mermaid
flowchart LR
    U[브라우저] -->|HTTPS| P[Nginx Proxy Manager]
    subgraph Pi[Raspberry Pi]
        P -->|:18080| F[frontend<br/>nginx + React]
        F -->|/api, /api/socket| B[backend<br/>Spring Boot]
        B --> D[(MariaDB)]
    end
```

```text
.
├── frontend/   React 클라이언트
├── backend/    Spring Boot API, 게임 소켓 서버
├── ai/         음성 감정 분석 서버와 학습 노트북
├── deploy/     운영용 Docker Compose, 배포 스크립트
├── docs/       README 이미지
└── exec/       2023년 프로젝트 산출물 (당시 배포 문서, 시연 시나리오)
```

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
# 3. 실행 (http://localhost:18080)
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
| `OPENVIDU_URL`, `OPENVIDU_SECRET` | | 비우면 음성 채팅 꺼짐 |
| `CORS_ALLOWED_ORIGIN` | | 기본값 `http://localhost:3000` |

### 프론트 환경변수 (빌드 시점에 적용)

| 이름 | 설명 |
|---|---|
| `REACT_APP_VOICE_API_URL` | 감정 분석 서버 주소. 비우면 콤보 보너스 없이 진행 |
| `REACT_APP_OPENVIDU_ENABLED` | `true`일 때만 음성 채팅 사용 |

## 배포

`main`에 머지하면 GitHub Actions가 테스트 → arm64 이미지 빌드 → GHCR 푸시 → SSH 배포를 수행합니다.
서버의 `~/Desktop/docker/spell-it`에 배포되며, 헬스체크에 실패하면 이전 버전으로 되돌립니다.

**Actions secrets**

| 이름 | 설명 |
|---|---|
| `SSH_HOST`, `SSH_PORT`, `SSH_USER` | 접속 정보 |
| `SSH_PRIVATE_KEY` | 배포 전용 개인키 |
| `SSH_KNOWN_HOSTS` | 서버 호스트 키 |

DB 비밀번호와 JWT 키는 첫 배포 때 서버의 `.env`에 자동 생성됩니다. `.env`를 지우면 기존 DB에 접속할 수 없으니 주의하세요.
포트를 바꾸려면 `.env`의 `HOST_PORT`를 수정합니다.

**리버스 프록시:** 마이크는 HTTPS에서만 동작하므로 SSL이 필요하고, 웹소켓 지원을 켜야 합니다.

## 알려진 제약

- 음성 인식은 Web Speech API를 지원하는 Chrome 사용을 권장합니다.
- 감정 분석 모델의 가중치 파일이 저장소에 없어 운영 환경에서는 콤보 추가 데미지가 꺼져 있습니다.
- 음성 채팅(OpenVidu 2.x)은 arm64를 지원하지 않아 라즈베리파이에서는 꺼져 있습니다.
- 게임 중 상대가 접속을 끊으면 남은 플레이어에게 알림이 가지 않습니다.

## 팀

| 이름 | GitHub |
|---|---|
| 강인주 | [@gij452](https://github.com/gij452) |
| 박소현 | [@foresec](https://github.com/foresec) |
| 이경창 | [@leekyungchang](https://github.com/leekyungchang) |
| 이재완 | [@jwlee-stack](https://github.com/jwlee-stack) |
| 이주찬 | [@Bigdog93](https://github.com/Bigdog93) |
| 이채은 | [@chaeni511](https://github.com/chaeni511) |
