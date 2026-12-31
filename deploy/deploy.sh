#!/usr/bin/env bash
# 서버(라즈베리파이 등 arm64, 또는 amd64)에서 실행되는 배포 스크립트 (GitHub Actions 가 SSH 로 호출)
# 사용법: echo "$GHCR_TOKEN" | ./deploy.sh <이미지 태그> <GHCR 사용자>
#         ./deploy.sh <이미지 태그>            # 이미지가 이미 있을 때 (롤백 등)
set -euo pipefail
cd "$(dirname "$0")"

TAG="${1:?이미지 태그가 필요합니다}"
REGISTRY_USER="${2:-}"
IMAGES=(ghcr.io/rigizer/spell-it-backend ghcr.io/rigizer/spell-it-frontend)
# 없어도 게임이 진행되는 서비스. 실패해도 배포를 실패로 처리하지 않는다.
AI_IMAGE=ghcr.io/rigizer/spell-it-ai

ARCH="$(docker version --format '{{.Server.Arch}}')"
case "$ARCH" in
  arm64|amd64) ;;
  *) echo "지원하지 않는 Docker 아키텍처입니다: $ARCH (64비트 OS 필요)" >&2; exit 1 ;;
esac

# 최초 배포 시 비밀값을 서버에서 생성한다. 저장소와 Actions 에는 남지 않는다.
if [ ! -f .env ]; then
  (
    umask 077
    {
      echo "HOST_PORT=18080"
      echo "DB_PASSWORD=$(openssl rand -hex 24)"
      echo "DB_ROOT_PASSWORD=$(openssl rand -hex 24)"
      echo "JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')"
    } > .env.tmp
  )
  mv .env.tmp .env
  echo ".env 를 새로 만들었습니다."
fi
HOST_PORT="$(sed -n 's/^HOST_PORT=//p' .env)"
HOST_PORT="${HOST_PORT:-18080}"

# 이미지는 amd64, arm64 를 한 태그에 담아 배포한다. 다른 CPU 용 이미지가 섞이면
# 컨테이너가 이유를 알기 어려운 오류로 계속 재시작하므로 실행 전에 확인한다.
check_arch() {
  local actual
  actual="$(docker image inspect --format '{{.Architecture}}' "$1")" || return 1
  if [ "$actual" != "$ARCH" ]; then
    echo "$1 이미지는 $actual 용입니다 (이 서버: $ARCH)" >&2
    return 1
  fi
}

if [ -n "$REGISTRY_USER" ]; then
  # 서버의 기존 docker 로그인 정보를 건드리지 않도록 임시 설정을 쓴다
  AUTH_DIR="$(mktemp -d)"
  trap 'rm -rf "$AUTH_DIR"' EXIT
  docker --config "$AUTH_DIR" login ghcr.io -u "$REGISTRY_USER" --password-stdin >/dev/null
  for image in "${IMAGES[@]}"; do
    docker --config "$AUTH_DIR" pull -q "$image:$TAG"
  done
fi
for image in "${IMAGES[@]}"; do
  check_arch "$image:$TAG"
done

start() {
  IMAGE_TAG="$1" docker compose up -d --remove-orphans db backend frontend || return 1
  for _ in $(seq 1 60); do
    # 비로그인 요청에 백엔드가 401 로 답하면 nginx → backend → DB 기동까지 끝난 상태
    code="$(curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:$HOST_PORT/api/healthcheck" || true)"
    if [ "$code" = 401 ] && curl -fsS -m 5 -o /dev/null "http://127.0.0.1:$HOST_PORT/"; then
      return 0
    fi
    sleep 5
  done
  echo "헬스체크 실패 (마지막 응답: $code)" >&2
  return 1
}

PREVIOUS="$(sed -n 's/^IMAGE_TAG=//p' .env)"
if ! start "$TAG"; then
  IMAGE_TAG="$TAG" docker compose ps -a >&2 || true
  IMAGE_TAG="$TAG" docker compose logs --tail 80 >&2 || true
  if [ -n "$PREVIOUS" ] && [ "$PREVIOUS" != "$TAG" ]; then
    echo "이전 버전($PREVIOUS)으로 되돌립니다." >&2
    start "$PREVIOUS" || echo "롤백도 실패했습니다." >&2
  fi
  exit 1
fi
# 이후 서버에서 직접 docker compose 를 실행해도 같은 버전을 쓰도록 기록
(umask 077; { grep -v '^IMAGE_TAG=' .env; echo "IMAGE_TAG=$TAG"; } > .env.tmp)
mv .env.tmp .env

# 게임이 정상으로 뜬 뒤에 받는다. 느린 서버에서 이미지를 푸는 동안에도 게임은 새 버전으로 동작한다.
start_ai() {
  if [ -n "$REGISTRY_USER" ]; then
    timeout 600 docker --config "$AUTH_DIR" pull -q "$AI_IMAGE:$TAG" || return 1
  fi
  check_arch "$AI_IMAGE:$TAG" || return 1
  IMAGE_TAG="$TAG" docker compose up -d --no-deps --pull never ai
}
start_ai || echo "경고: 감정 분석 서버를 갱신하지 못했습니다. 게임 배포는 완료됐고, 이전 감정 분석 서버가 있으면 그대로 동작합니다." >&2

# 현재/직전 버전을 제외한 이 서비스의 이미지만 정리
for image in "${IMAGES[@]}" "$AI_IMAGE"; do
  docker images "$image" --format '{{.Tag}}' | while read -r old; do
    case "$old" in "$TAG"|"$PREVIOUS"|"<none>") ;; *) docker rmi "$image:$old" >/dev/null || true ;; esac
  done
done

IMAGE_TAG="$TAG" docker compose ps
echo "배포 완료: $TAG (포트 $HOST_PORT)"
