#!/usr/bin/env bash
# Compose smoke check (design D11): starts the local system from empty volumes, checks that every service is
# healthy and that the runtime guarantees hold, restarts it without removing volumes, and checks again.
# Runs in CI as the compose-smoke job, and locally from the repository root. It always ends with `down -v`.
#
#   scripts/compose-smoke.sh
#
# SMOKE_WAIT_TIMEOUT (seconds, default 600) bounds each wait for the services to become healthy.
set -uo pipefail

cd "$(dirname "$0")/.." || exit 1

WAIT_TIMEOUT="${SMOKE_WAIT_TIMEOUT:-600}"
INGESTER_DB_PASSWORD="${INGESTER_DB_PASSWORD:-ingester}"
ANSWERING_DB_PASSWORD="${ANSWERING_DB_PASSWORD:-answering}"
EXPECTED_EMBEDDING_BASE_URL="http://embedding:80"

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
    for deployable in ingester answering; do
        address=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' \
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

schema_history_counts() {
    echo "ingester=$(psql_admin ingester 'SELECT count(*) FROM flyway_schema_history')" \
        "answering=$(psql_admin answering 'SELECT count(*) FROM flyway_schema_history')"
}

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

echo "--- Restart without removing volumes ---"
before=$(schema_history_counts)
docker compose down
start_and_wait
check_all_healthy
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
