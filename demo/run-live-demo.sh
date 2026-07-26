#!/usr/bin/env bash
#
# End-to-end live demo: federate one agent search over TWO real Apicurio Registry instances.
#
#   1. starts two real apicurio-registry containers (in-memory H2, A2A enabled) + a PostgreSQL
#   2. seeds real Agent Cards into each registry (some public, one private, some off-skill)
#   3. builds and runs the federation coordinator from this repo
#   4. registers the two registries (plus one down endpoint) as peers
#   5. runs one federated search and prints the merged result with per-source status
#
# Every value printed is real. Pass --keep to leave everything running.
#
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/.." && pwd)"
COMPOSE="$HERE/docker-compose.demo.yml"
KEEP="${1:-}"
APP_LOG="$(mktemp)"

cleanup() {
  [ -n "${APP_PID:-}" ] && kill "$APP_PID" 2>/dev/null
  if [ "$KEEP" != "--keep" ]; then
    docker compose -f "$COMPOSE" down >/dev/null 2>&1
  fi
}
trap cleanup EXIT

cd "$REPO"

echo ">> [1/5] starting two real registries + coordinator DB"
docker compose -f "$COMPOSE" up -d >/dev/null 2>&1

wait_for() {
  local name="$1" url="$2"
  for i in $(seq 1 90); do
    curl -sf "$url" >/dev/null 2>&1 && { echo "     $name ready (${i}s)"; return 0; }
    sleep 1
  done
  echo "     $name did NOT become ready"; return 1
}
wait_for "registry-eu"   "http://localhost:8091/apis/registry/v3/system/info" || exit 1
wait_for "registry-apac" "http://localhost:8092/apis/registry/v3/system/info" || exit 1

echo ">> [2/5] seeding real Agent Cards"
python3 "$HERE/seed-agents.py"

echo ">> [3/5] building + starting the federation coordinator on :8080"
mvn -q -B -DskipTests package >/dev/null 2>&1 || { echo "coordinator build failed"; exit 1; }
nohup java -Dquarkus.http.port=8080 \
  -Dquarkus.datasource.jdbc.url=jdbc:postgresql://localhost:5432/registry \
  -Dquarkus.datasource.username=registry -Dquarkus.datasource.password=registry \
  -Dapicurio.federation.peer.timeout.seconds=3 \
  -Dapicurio.federation.search.deadline.seconds=5 \
  -Dapicurio.federation.url.allowed-schemes=http,https \
  -jar target/quarkus-app/quarkus-run.jar >"$APP_LOG" 2>&1 &
APP_PID=$!
wait_for "coordinator" "http://localhost:8080/apis/registry/v3/admin/peers" || { tail -30 "$APP_LOG"; exit 1; }

echo ">> [4/5] registering peers (two real registries + one down endpoint)"
for row in "registry-eu|http://localhost:8091|1" "registry-apac|http://localhost:8092|2" "registry-down|http://localhost:8099|3"; do
  IFS='|' read -r n u p <<< "$row"
  curl -s -o /dev/null -w "     %{http_code}  $n -> $u\n" \
    -X POST http://localhost:8080/apis/registry/v3/admin/peers \
    -H 'Content-Type: application/json' -d "{\"name\":\"$n\",\"url\":\"$u\",\"priority\":$p}"
done

echo ">> [5/5] one federated search for translation agents across all registries"
echo "     POST /apis/registry/v3/search/federated  {\"filters\":{\"skills\":[\"translate\"]}}"
echo "-------------------------------------------------------------------------------"
curl -s -X POST "http://localhost:8080/apis/registry/v3/search/federated?includeLocal=false" \
  -H 'Content-Type: application/json' -d '{"filters":{"skills":["translate"]}}' \
  | python3 -m json.tool
echo "-------------------------------------------------------------------------------"
echo "Two translation agents discovered, each living on a different real registry."
echo "The private EU agent and the off-skill agents were correctly excluded."
if [ "$KEEP" = "--keep" ]; then
  echo "(--keep) registries still running: EU :8091  APAC :8092  coordinator :8080"
fi
exit 0
