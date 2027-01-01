# 읽기만 한다.
main() {
  set -u
  PORT=23478; fail=0
  cd ~/Desktop/docker/spell-it || return 1
  tag=$(sed -n 's/^IMAGE_TAG=//p' .env)
  for s in db backend frontend ai turn; do
    docker inspect "spell-it-$s-1" --format "OUT $s {{.State.Status}} health={{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}} restarts={{.RestartCount}} oom={{.State.OOMKilled}} started={{.State.StartedAt}} image={{.Config.Image}}" || fail=1
  done
  for s in db backend frontend ai turn; do
    want=$(docker compose config --hash "$s" | awk '{print $2}')
    have=$(docker inspect --format '{{index .Config.Labels "com.docker.compose.config-hash"}}' "spell-it-$s-1")
    [ "$want" = "$have" ] && echo "OUT $s 설정일치=yes" || { echo "OUT $s 설정일치=no"; fail=1; }
  done
  echo "OUT 호스트 리스닝 $PORT: udp $(ss -Hlun "sport = :$PORT" | wc -l), tcp $(ss -Hltn "sport = :$PORT" | wc -l)"
  docker inspect spell-it-backend-1 --format '{{range .Config.Env}}{{println .}}{{end}}' | awk -F= '$1=="TURN_PORT"{print "OUT 백엔드 TURN_PORT=" $2} $1=="TURN_SECRET"{print "OUT 백엔드 음성 채팅 비밀값 있음: " (length($0)>12?"yes":"no")}'
  u="http://127.0.0.1:$(sed -n 's/^HOST_PORT=//p' .env)"
  curl -s -m 5 -o /dev/null -w 'OUT 화면 %{http_code}\n' "$u/"
  curl -s -m 5 -o /dev/null -w 'OUT API %{http_code}\n' "$u/api/healthcheck"
  curl -s -m 3 -o /dev/null -w 'OUT 웹소켓 %{http_code}\n' "$u/api/socket" -H 'Connection: Upgrade' -H 'Upgrade: websocket' -H 'Sec-WebSocket-Version: 13' -H 'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ=='
  echo "OUT 백엔드 ERROR 로그 수: $(docker logs spell-it-backend-1 2>&1 | grep -c ' ERROR ')"
  echo "OUT 다시 시작 중인 컨테이너 수(서버 전체): $(docker ps -q --filter status=restarting | wc -l)"
  return $fail
}
main
