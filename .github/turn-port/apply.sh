# spell-it 의 turn, backend 만 다시 만든다. 공개 로그이므로 주소, .env 내용, 다른 서비스의 이름은 출력하지 않는다.
# deploy.sh 는 .env 의 IMAGE_TAG 줄을 다시 쓰고 db 등도 함께 다루므로, 같은 순서를 두 서비스에만 적용한다.
main() {
  set -u
  trap '' HUP PIPE # SSH 가 끊겨도 되돌리기까지 끝낸다
  PORT=23478
  cd ~/Desktop/docker/spell-it || return 1
  url="http://127.0.0.1:$(sed -n 's/^HOST_PORT=//p' .env)"
  api() { curl -s -o /dev/null -m 3 -w '%{http_code}' "$url/api/healthcheck"; }
  others() { docker ps -aq --no-trunc | xargs docker inspect --format '{{.Id}} {{.State.StartedAt}} {{.Name}}' | grep -vE ' /spell-it-(turn|backend)-1$' | sort; }
  wait_api() {
    for _ in $(seq 1 90); do [ "$(api)" = 401 ] && return 0; sleep 2; done
    return 1
  }

  tag=$(sed -n 's/^IMAGE_TAG=//p' .env)
  for s in backend frontend ai; do
    [ "$(docker inspect --format '{{.Config.Image}}' spell-it-$s-1)" = "ghcr.io/rigizer/spell-it-$s:$tag" ] || { echo "OUT 중단: $s 버전이 .env 와 다름"; return 1; }
  done
  if [ -n "$(ss -Hlun "sport = :$PORT"; ss -Hltn "sport = :$PORT"; docker ps -q --filter "publish=$PORT")" ]; then echo "OUT 중단: $PORT 사용 중"; return 1; fi
  if grep -q '^TURN_PORT=' .env; then echo "OUT 중단: TURN_PORT 가 이미 있음"; return 1; fi
  [ "$(api)" = 401 ] || { echo "OUT 중단: 시작 전 API 가 정상이 아님"; return 1; }
  n=$(docker exec spell-it-frontend-1 cat /proc/net/tcp </dev/null | awk '$4=="01" && $3 ~ /:1F90$/' | wc -l)
  echo "OUT 진행 중인 백엔드 연결 수: $n"
  [ "$n" = 0 ] || { echo "OUT 중단: 접속 중인 사용자가 있음"; return 1; }

  before=$(others)
  bak=".env.bak-turnport-$(date +%Y%m%d%H%M%S)"
  cp -p .env "$bak" || return 1
  (umask 077; { sed -e '$a\' .env; echo "TURN_PORT=$PORT"; } > .env.tmp) && chmod --reference=.env .env.tmp || { rm -f .env.tmp; return 1; }
  if [ "$(grep -v '^TURN_PORT=' .env.tmp | sha256sum)" != "$(sed -e '$a\' "$bak" | sha256sum)" ]; then
    rm -f .env.tmp; echo "OUT 중단: .env 의 다른 줄이 달라짐"; return 1
  fi
  mv .env.tmp .env
  echo "OUT .env 수정 완료: 백업 $bak 권한 $(stat -c %a "$bak"), .env 권한 $(stat -c %a .env), 나머지 줄 동일"

  result=0
  if ! timeout 300 docker compose up -d --no-deps --wait --wait-timeout 60 turn </dev/null >/dev/null 2>"$HOME/.turn-port.err"; then
    echo "OUT turn 시작 실패: $(grep -oE 'address already in use|port is already allocated|Pool overlaps|unhealthy|exited' "$HOME/.turn-port.err" | sort -u | paste -sd,)"
    docker compose rm -sf turn </dev/null >/dev/null 2>&1
    cp -p "$bak" .env.tmp && mv .env.tmp .env
    echo "OUT .env 를 되돌림. 백엔드는 건드리지 않음"
    result=1
  else
    echo "OUT turn 정상 시작"
    probe=$(mktemp)
    (while :; do echo "$(date +%s.%N) $(api)"; sleep 0.5; done) > "$probe" 2>/dev/null & pid=$!
    sleep 2
    docker compose stop --timeout 30 backend </dev/null >/dev/null 2>&1
    docker compose up -d --no-deps --pull never backend </dev/null >/dev/null 2>&1 || echo "OUT backend up 명령 실패"
    if wait_api; then
      echo "OUT 백엔드 정상"
    else
      echo "OUT 백엔드가 정상이 되지 않아 되돌림"
      result=1
      cp -p "$bak" .env.tmp && mv .env.tmp .env
      docker compose rm -sf turn </dev/null >/dev/null 2>&1
      # 처음 상태와 같이 음성 채팅을 끈 채로 띄운다
      TURN_SECRET='' docker compose up -d --no-deps --pull never --force-recreate backend </dev/null >/dev/null 2>&1
      wait_api && echo "OUT 되돌린 백엔드 정상" || echo "OUT 되돌린 백엔드도 비정상"
    fi
    sleep 3; kill $pid; wait $pid 2>/dev/null
    awk '$2!="401"{if(!a)a=$1; b=""} $2=="401"&&a&&!b{b=$1} END{printf "OUT API 중단 시간 %.1f초\n", a?b-a:0}' "$probe"
    rm -f "$probe"
  fi
  rm -f "$HOME/.turn-port.err"
  [ "$before" = "$(others)" ] && echo "OUT turn, backend 외 모든 컨테이너: 재생성/재시작 없음" || echo "OUT 주의: 다른 컨테이너 중 상태가 바뀐 것이 있음"
  return $result
}
main
