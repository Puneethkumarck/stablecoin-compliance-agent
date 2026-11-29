#!/usr/bin/env bash
# Compose smoke check (#3 design D11, #9 design D7): starts the local system from empty volumes, checks that every service is
# healthy and that the runtime guarantees hold, restarts it without removing volumes, and checks again.
# Runs in CI as the compose-smoke job, and locally from the repository root. It always ends with `down -v`.
#
#   scripts/compose-smoke.sh
#
# SMOKE_WAIT_TIMEOUT (seconds, default 600) bounds each wait for the services to become healthy.
# DEPLOYABLE_JARS=prebuilt makes the images copy the deployable jars already built on the host
# (./gradlew :ingester:ingester-app:bootJar :answering:answering-app:bootJar), as CI does (#51 design D11).
# The default, build, compiles them inside the image build.
set -uo pipefail

cd "$(dirname "$0")/.." || exit 1

WAIT_TIMEOUT="${SMOKE_WAIT_TIMEOUT:-600}"
INGESTER_DB_PASSWORD="${INGESTER_DB_PASSWORD:-ingester}"
ANSWERING_DB_PASSWORD="${ANSWERING_DB_PASSWORD:-answering}"
EXPECTED_EMBEDDING_BASE_URL="http://embedding:80"
WEB_URL="http://127.0.0.1:3000"

failures=0

pass() { echo "ok:   $*"; }
fail() {
    echo "FAIL: $*" >&2
    failures=$((failures + 1))
}
# A failure that leaves nothing sensible to check afterwards.
abort() {
    echo "FAIL: $*" >&2
    exit 1
}

finish() {
    local status=$?
    if [ "$status" -ne 0 ]; then
        echo "--- Logs of every service ---"
        docker compose logs --no-color --timestamps
    fi
    echo "--- Removing the local system and its volumes ---"
    docker compose down -v --remove-orphans
    exit "$status"
}
trap finish EXIT

# SQL as the image's superuser, over the Unix socket.
psql_admin() {
    docker compose exec -T postgres psql -U postgres -d "$1" -tAc "$2"
}

# A connection over TCP with the role's correct password, so a refusal can only be a privilege refusal.
psql_as() {
    local role=$1 password=$2 database=$3
    docker compose exec -T -e PGPASSWORD="$password" postgres \
        psql -h 127.0.0.1 -U "$role" -d "$database" -tAc 'SELECT current_user' 2>&1
}

check_health_checks_defined() {
    local config missing
    config=$(docker compose config --format json) || abort "compose.yaml is not valid"
    missing=$(echo "$config" \
        | jq -r '.services | to_entries[] | select((.value.healthcheck == null) or (.value.healthcheck.disable == true)) | .key')
    if [ -n "$missing" ]; then
        abort "services without a health check (up --wait would treat them as ready): $(echo "$missing" | tr '\n' ' ')"
    fi
    pass "every service defines a health check"
}

start_and_wait() {
    if ! docker compose up -d "$@" --wait --wait-timeout "$WAIT_TIMEOUT"; then
        docker compose ps --all
        abort "the local system did not become healthy within ${WAIT_TIMEOUT}s"
    fi
}

check_all_healthy() {
    local services unhealthy=""
    services=$(docker compose config --services)
    for service in $services; do
        local health
        health=$(docker compose ps --all --format '{{.Health}}' "$service")
        [ "$health" = "healthy" ] || unhealthy="$unhealthy $service($health)"
    done
    if [ -n "$unhealthy" ]; then
        abort "services not healthy:$unhealthy"
    fi
    pass "every service is healthy: $(echo "$services" | tr '\n' ' ')"
}

check_role_isolation() {
    local role password own other output
    for pair in "ingester:$INGESTER_DB_PASSWORD:answering" "answering:$ANSWERING_DB_PASSWORD:ingester"; do
        IFS=: read -r role password other <<<"$pair"
        own=$role
        output=$(psql_as "$role" "$password" "$own")
        if [ "$output" = "$role" ]; then
            pass "role $role connects to database $own"
        else
            fail "role $role cannot connect to its own database $own: $output"
        fi
        output=$(psql_as "$role" "$password" "$other")
        if grep -q "permission denied for database \"$other\"" <<<"$output"; then
            pass "role $role is refused by database $other"
        else
            fail "role $role was not refused for lack of permission by database $other: $output"
        fi
    done
    # A NULL datacl means the default privileges, which grant PUBLIC CONNECT.
    local public_acl
    public_acl=$(psql_admin postgres \
        "SELECT datname FROM pg_database, aclexplode(coalesce(datacl, acldefault('d', datdba))) acl WHERE datname IN ('ingester', 'answering') AND acl.grantee = 0 AND acl.privilege_type = 'CONNECT'")
    if [ -z "$public_acl" ]; then
        pass "PUBLIC holds no connect privilege on either database"
    else
        fail "PUBLIC holds a connect privilege on: $public_acl"
    fi
}

check_vector_extension() {
    local version
    version=$(psql_admin answering "SELECT extversion FROM pg_extension WHERE extname = 'vector'")
    if [ -n "$version" ]; then
        pass "answering has the vector extension ($version)"
    else
        fail "answering has no vector extension"
    fi
}

check_kafka() {
    # Captured first and matched with here-strings: under pipefail, grep -q ending a pipe early can fail it.
    local settings
    settings=$(docker compose exec -T kafka /opt/kafka/bin/kafka-configs.sh --bootstrap-server localhost:9092 \
        --entity-type brokers --entity-name 1 --describe --all | awk '{print $1}')
    for expected in auto.create.topics.enable=false offsets.topic.replication.factor=1 \
        transaction.state.log.replication.factor=1; do
        if grep -qx "$expected" <<<"$settings"; then
            pass "kafka has $expected"
        else
            fail "kafka does not have $expected: $(grep "^${expected%%=*}=" <<<"$settings")"
        fi
    done
}

# Passes when the broker has the topic with that many partitions.
check_topic() {
    local topic=$1 expected_partitions=$2 description partitions
    description=$(docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 \
        --describe --topic "$topic" 2>&1) || true
    partitions=$(sed -n 's/.*PartitionCount: *\([0-9]*\).*/\1/p' <<<"$description" | head -n 1)
    if [ "$partitions" = "$expected_partitions" ]; then
        pass "kafka has topic $topic with $expected_partitions partitions"
    else
        fail "kafka has no topic $topic with $expected_partitions partitions: ${description:-no output}"
    fi
}

# The ingester creates the topics it writes, since the broker auto-creates none (#5). Three partitions is a placeholder.
check_ingester_topics() {
    check_topic source.fetch-failed 3
}

# Answering creates the dead-letter topics it writes, for the same reason (#8). One partition is a placeholder.
check_answering_topics() {
    check_topic source.fetch-failed.dlt 1
}

check_ingester_ports() {
    # For an exposed but unpublished port, Compose v5 prints "invalid IP:0" and exits 0; other versions exit non-zero.
    local mapping
    if ! mapping=$(docker compose port ingester 8081 2>/dev/null) || [ -z "$mapping" ] || [[ "$mapping" == *:0 ]]; then
        pass "the ingester's management port is not published"
    else
        fail "the ingester publishes its management port on the host at $mapping"
    fi
    local published
    published=$(docker inspect --format '{{json .NetworkSettings.Ports}}' "$(docker compose ps -q ingester)" \
        | jq -r '[.[]? // empty | .[]? | .HostPort] | join(" ")')
    if [ -z "$published" ]; then
        pass "the ingester publishes no host port"
    else
        fail "the ingester publishes host ports: $published"
    fi
    # curl exits 7 when the connection is refused.
    docker compose exec -T ingester curl -s -o /dev/null --max-time 5 http://localhost:8080/
    local status=$?
    if [ "$status" -eq 7 ]; then
        pass "the ingester refuses connections on application port 8080"
    else
        fail "the ingester did not refuse a connection on application port 8080 (curl exit $status)"
    fi
    local health
    health=$(docker compose exec -T answering curl -fsS --max-time 5 http://ingester:8081/actuator/health)
    if grep -q '"status":"UP"' <<<"$health"; then
        pass "the ingester's health is UP from the Compose network"
    else
        fail "the ingester's health is not reachable from the Compose network"
    fi
}

check_connections() {
    local deployable address seen
    # Read from Compose, since COMPOSE_PROJECT_NAME or -p would change it.
    local DEFAULT_NETWORK
    DEFAULT_NETWORK=$(docker compose config --format json | jq -r '.networks.default.name')
    for deployable in ingester answering; do
        # The default network only: Answering is also on the web network, and its address there is not the one
        # PostgreSQL sees.
        address=$(docker inspect --format "{{(index .NetworkSettings.Networks \"$DEFAULT_NETWORK\").IPAddress}}" \
            "$(docker compose ps -q "$deployable")")
        seen=$(psql_admin postgres \
            "SELECT DISTINCT datname || ' as ' || usename FROM pg_stat_activity WHERE client_addr = '$address'")
        if [ "$seen" = "$deployable as $deployable" ]; then
            pass "$deployable is connected to database $deployable as role $deployable"
        else
            fail "$deployable's connections are not only to database $deployable as role $deployable: ${seen:-none}"
        fi
    done
}

check_embedding_url() {
    local deployable url
    for deployable in ingester answering; do
        url=$(docker compose exec -T "$deployable" printenv EMBEDDING_BASE_URL)
        if [ "$url" = "$EXPECTED_EMBEDDING_BASE_URL" ]; then
            pass "$deployable is given EMBEDDING_BASE_URL=$url"
        else
            fail "$deployable is given EMBEDDING_BASE_URL=${url:-nothing}, not $EXPECTED_EMBEDDING_BASE_URL"
        fi
    done
}

# The web app (#9): serves its page, forwards /answering/ to the configured Answering, and reaches nothing else.
check_web_app() {
    local page health
    # Retried on a refused connection: once, on OrbStack, the host port refused for a moment after the
    # container was healthy.
    page=$(curl -fsS --max-time 10 --retry 5 --retry-connrefused --retry-delay 2 "$WEB_URL/" 2>&1)
    if grep -q '<div id="root"></div>' <<<"$page"; then
        pass "the web app serves its page on the host at $WEB_URL"
    else
        fail "the web app does not serve its page at $WEB_URL: $page"
    fi
    # The page alone proves little: the app's fallback serves it for any path. Its script must be JavaScript.
    local script content_type missing
    script=$(sed -n 's/.*<script type="module"[^>]* src="\([^"]*\)".*/\1/p' <<<"$page" | head -n 1)
    content_type=$(curl -fsS --max-time 10 -o /dev/null -w '%{content_type}' "$WEB_URL$script" 2>&1)
    if [ -n "$script" ] && [[ "$content_type" == *javascript* ]]; then
        pass "the web app serves its script $script as JavaScript"
    else
        fail "the web app does not serve its script '${script:-none in the page}' as JavaScript: $content_type"
    fi
    missing=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "$WEB_URL/assets/no-such-file.js" 2>&1)
    if [ "$missing" = "404" ]; then
        pass "the web app answers a missing asset with 404"
    else
        fail "the web app answers a missing asset with $missing, not 404"
    fi
    health=$(curl -fsS --max-time 10 --retry 5 --retry-connrefused --retry-delay 2 "$WEB_URL/answering/actuator/health" 2>&1)
    if grep -q '"status":"UP"' <<<"$health"; then
        pass "a health request through the web app reaches Answering"
    else
        fail "a health request through the web app does not reach Answering: $health"
    fi
}

check_web_isolation() {
    local control output status
    # Positive control: wget is there and the container runs, so a failure below means the name is unknown.
    control=$(docker compose exec -T web wget -q -T 5 -O - http://answering:8080/actuator/health 2>&1)
    if grep -q '"status":"UP"' <<<"$control"; then
        pass "the web app reaches Answering on the web network"
    else
        fail "the web app cannot reach Answering on the web network: $control"
    fi
    local target host
    for target in ingester:8081 postgres:5432 kafka:9092 embedding:80; do
        host=${target%%:*}
        output=$(docker compose exec -T web wget -q -T 5 -O /dev/null "http://$target/" 2>&1)
        status=$?
        if [ "$status" -ne 0 ] && grep -q "bad address '$host" <<<"$output"; then
            pass "the web app cannot resolve $host"
        else
            fail "the web app did not fail to resolve $host (wget exit $status): $output"
        fi
    done
    local mapping
    mapping=$(docker compose port web 80 2>&1)
    if [ "$mapping" = "127.0.0.1:3000" ]; then
        pass "the web app is published on loopback only, at $mapping"
    else
        fail "the web app is published at $mapping, not 127.0.0.1:3000"
    fi
}

check_web_configuration() {
    local service nginx served base_url proxy_pass
    # Each command must succeed and return something, or a broken command would read as "names no ingester".
    if ! service=$(docker compose config --format json | jq -ce '.services.web') || [ -z "$service" ]; then
        fail "cannot read the web service's Compose configuration: $service"
    elif grep -qi ingester <<<"$service"; then
        fail "the web service's Compose configuration names the ingester: $service"
    else
        pass "the web service's Compose configuration names no ingester"
    fi
    local nginx_ok=1
    if ! nginx=$(docker compose exec -T web nginx -T 2>&1) || ! grep -q 'server {' <<<"$nginx"; then
        fail "cannot read the web app's nginx configuration: $nginx"
        nginx_ok=0
    fi
    # grep exits 1 when it finds nothing, which is the passing case; 2 means it could not search.
    served=$(docker compose exec -T web grep -rliE 'ingester' /usr/share/nginx/html 2>&1)
    if [ $? -gt 1 ]; then
        fail "cannot search the web app's served files: $served"
    elif [ "$nginx_ok" -eq 0 ]; then
        fail "cannot tell whether the web app's nginx configuration names the ingester"
    elif grep -qi ingester <<<"$nginx" || [ -n "$served" ]; then
        fail "the web app's nginx configuration or served files name the ingester: ${served:-nginx -T}"
    else
        pass "the web app's nginx configuration and served files name no ingester"
    fi
    served=$(docker compose exec -T web grep -rlE 'answering:|localhost|:8080' /usr/share/nginx/html 2>&1)
    if [ $? -gt 1 ]; then
        fail "cannot search the web app's served files: $served"
    elif [ -z "$served" ]; then
        pass "the web app's served files contain no Answering address"
    else
        fail "the web app's served files contain an Answering address: $served"
    fi
    base_url=$(docker compose exec -T web printenv ANSWERING_BASE_URL)
    proxy_pass=$(sed -n 's/^ *proxy_pass \(.*\);$/\1/p' <<<"$nginx")
    if [ -n "$base_url" ] && [ "$proxy_pass" = "$base_url/" ]; then
        pass "the web app forwards /answering/ to its configured ANSWERING_BASE_URL ($base_url)"
    else
        fail "the web app forwards to '${proxy_pass:-nothing}', not its configured ANSWERING_BASE_URL '${base_url:-unset}'"
    fi
}

schema_history_counts() {
    echo "ingester=$(psql_admin ingester 'SELECT count(*) FROM flyway_schema_history')" \
        "answering=$(psql_admin answering 'SELECT count(*) FROM flyway_schema_history')"
}

# A prebuilt image build copies these jars; check them here, before any image is built (#51 design D11).
PREBUILT_JARS=(ingester/ingester-app/build/libs/ingester-app.jar answering/answering-app/build/libs/answering-app.jar)
if [ "${DEPLOYABLE_JARS:-build}" = prebuilt ]; then
    for jar in "${PREBUILT_JARS[@]}"; do
        [ -f "$jar" ] || abort "DEPLOYABLE_JARS=prebuilt but $jar is missing: run ./gradlew :ingester:ingester-app:bootJar :answering:answering-app:bootJar first"
    done
    pass "prebuilt jars present: ${PREBUILT_JARS[*]}"
fi

echo "--- Starting from empty volumes ---"
docker compose down -v --remove-orphans
check_health_checks_defined
start_and_wait --build
check_all_healthy

echo "--- Runtime guarantees ---"
check_role_isolation
check_vector_extension
check_kafka
check_ingester_topics
check_answering_topics
check_ingester_ports
check_connections
check_embedding_url
check_web_app
check_web_isolation
check_web_configuration

echo "--- Restart without removing volumes ---"
before=$(schema_history_counts)
docker compose down
start_and_wait
check_all_healthy
check_web_app
check_web_isolation
check_web_configuration
after=$(schema_history_counts)
if [ "$before" = "$after" ]; then
    pass "schema histories unchanged after restart ($after)"
else
    fail "schema histories changed after restart: before $before, after $after"
fi

if [ "$failures" -gt 0 ]; then
    echo "$failures check(s) failed" >&2
    exit 1
fi
echo "Compose smoke check passed"
