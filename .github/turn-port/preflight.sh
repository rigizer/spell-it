# 읽기만 한다. 공개 로그이므로 주소, .env 내용, 다른 서비스의 이름은 출력하지 않는다.
main() {
  set -u
  PORT=23478
  cd ~/Desktop/docker/spell-it || return 1
  fail=0
  bad() { echo "OUT 중단 사유: $*"; fail=1; }

  for p in udp tcp; do
    case $p in udp) o=-Hlun ;; tcp) o=-Hltn ;; esac
    n=$(ss $o "sport = :$PORT" | wc -l) || bad "ss 실행 실패"
    d=$(docker ps -q --filter "publish=$PORT/$p" | wc -l)
    own=$(docker ps -q --filter "publish=$PORT/$p" --filter label=com.docker.compose.project=spell-it | wc -l)
    echo "OUT $PORT/$p 리스닝 $n, 도커 컨테이너 $d (spell-it $own)"
    if [ "$n" != 0 ] || [ "$d" != 0 ]; then
      if [ "$own" != 0 ]; then echo "OUT $PORT/$p 는 이미 spell-it 이 사용 중"
      elif [ "$d" != 0 ]; then bad "$PORT/$p 를 다른 도커 컨테이너가 사용 중"
      else bad "$PORT/$p 를 도커가 아닌 프로세스가 사용 중"; fi
    fi
  done

  sha256sum compose.yml deploy.sh | sed 's/^/OUT /'
  echo "OUT .env 권한 $(stat -c %a .env) 일반파일=$([ -L .env ] && echo no || echo yes) 본인소유=$([ -O .env ] && echo yes || echo no)"
  for k in TURN_SECRET TURN_PORT TURN_HOST TURN_NET IMAGE_TAG; do
    echo "OUT .env $k 줄 수 $(grep -c "^$k=" .env), 값 있음 $(grep -c "^$k=." .env)"
  done
  tag=$(sed -n 's/^IMAGE_TAG=//p' .env)
  echo "OUT .env 버전 $tag"
  for s in db backend frontend ai turn; do
    c=spell-it-$s-1
    docker inspect "$c" --format '{{.State.Status}} restarts={{.RestartCount}} image={{.Config.Image}}' 2>/dev/null | sed "s/^/OUT $s /" || true
    id=$(docker inspect "$c" --format '{{.Id}}' 2>/dev/null) || { echo "OUT $s 컨테이너 없음"; continue; }
    want=$(docker compose config --hash "$s" | awk '{print $2}')
    have=$(docker inspect --format '{{index .Config.Labels "com.docker.compose.config-hash"}}' "$id")
    i1=$(docker image inspect --format '{{.Id}}' "$(docker inspect --format '{{.Config.Image}}' "$id")")
    i2=$(docker inspect --format '{{.Image}}' "$id")
    echo "OUT $s 설정일치=$([ "$want" = "$have" ] && echo yes || echo no) 이미지일치=$([ "$i1" = "$i2" ] && echo yes || echo no)"
  done
  echo "OUT turn 이미지 있음: $(docker image inspect coturn/coturn:4.19.2 >/dev/null 2>&1 && echo yes || echo no), python3: $(command -v python3 >/dev/null && echo yes || echo no), compose $(docker compose version --short)"
  echo "OUT 진행 중인 백엔드 연결(웹소켓) 수: $(docker exec spell-it-frontend-1 cat /proc/net/tcp </dev/null | awk '$4=="01" && $3 ~ /:1F90$/' | wc -l)"
  return $fail
}
main
