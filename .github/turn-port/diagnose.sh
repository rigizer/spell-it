# 읽기만 한다. 다른 서비스의 이름과 이미지는 출력하지 않고 '다른 컨테이너 N' 으로만 구분한다.
main() {
  set -u
  from=2027-01-01T12:04:00; to=2027-01-01T12:06:00
  snap() { docker ps -aq --no-trunc | xargs docker inspect --format '{{.Id}} {{.State.StartedAt}} {{.Name}}' | sort; }
  echo "OUT 컨테이너 수: 전체 $(docker ps -aq | wc -l), 실행 중 $(docker ps -q | wc -l)"
  i=0
  for id in $(docker ps -aq --no-trunc); do
    docker inspect "$id" --format '{{.Name}}' | grep -q '^/spell-it-' && continue
    i=$((i+1))
    docker inspect "$id" --format '{{.State.StartedAt}} {{.Created}} {{.State.Status}} {{.RestartCount}} {{.State.ExitCode}} {{.HostConfig.RestartPolicy.Name}}' |
      awk -v n=$i -v f=$from '$1>=f || $2>=f || $4>0 {print "OUT 다른 컨테이너 " n ": 시작 " $1 " 생성 " $2 " 상태 " $3 " 재시작 " $4 " 종료코드 " $5 " 정책 " $6}'
  done
  echo "OUT 변경 시간대의 도커 이벤트(spell-it 제외):"
  docker events --since "${from}Z" --until "${to}Z" --filter type=container --format '{{.Time}} {{.Action}} {{.Actor.ID}} {{.Actor.Attributes.name}} {{.Actor.Attributes.exitCode}}' |
    grep -vE '(exec_|health_status)' | awk '$4 !~ /spell-it-(turn|backend)-1/ {if(!($3 in k))k[$3]=++c; print "OUT 이벤트 " $1 " " $2 " 대상" k[$3] ($4 ~ /spell-it/ ? "(spell-it)" : "(다른 것)") " 종료코드 " $5}' | head -40
  a=$(snap); sleep 90; b=$(snap)
  echo "OUT 아무것도 하지 않은 90초 동안 바뀐 컨테이너 수: $(comm -13 <(echo "$a") <(echo "$b") | wc -l)"
}
main
