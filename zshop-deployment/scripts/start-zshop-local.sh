#!/usr/bin/env bash
##script créé via prompt chatGPT
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEPLOYMENT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
ROOT_DIR="$(cd "$DEPLOYMENT_DIR/.." && pwd)"
DOCKER_DIR="$DEPLOYMENT_DIR/docker"
COMPOSE_FILE="$DOCKER_DIR/docker-compose-local.yaml"
PID_DIR="$DEPLOYMENT_DIR/.pids"

command -v curl >/dev/null || {
  echo "curl est requis pour les sondes de santé." >&2
  exit 1
}

mkdir -p "$PID_DIR"

wait_for_port() {
  local host="$1"
  local port="$2"
  local name="$3"

  echo "Attente de $name sur $host:$port..."

  local deadline=$((SECONDS + 120))
  until (echo > /dev/tcp/"$host"/"$port") >/dev/null 2>&1; do
    if (( SECONDS >= deadline )); then
      echo "Timeout : $name inaccessible sur $host:$port." >&2
      return 1
    fi
    sleep 1
  done

  echo "$name prêt."
}

wait_for_readiness() {
  local port="$1"
  local project="$2"
  local url="http://localhost:$port/actuator/health/readiness"
  local deadline=$((SECONDS + 180))
  local status

  echo "Attente de $project prêt à recevoir du trafic..."

  while true; do
    if status="$(curl --silent --output /dev/null --max-time 5 \
                       --write-out '%{http_code}' "$url")" &&
       [[ "$status" == "200" ]]; then
      echo "$project prêt."
      return 0
    fi

    if (( SECONDS >= deadline )); then
      echo "Timeout : $project non prêt. Voir $ROOT_DIR/$project/bootRun.log" >&2
      return 1
    fi
    sleep 2
  done
}

start_service() {
  local project="$1"
  local pid_file="$2"

  echo "Démarrage de $project..."

  cd "$ROOT_DIR/$project"
  ./gradlew bootRun > bootRun.log 2>&1 &

  echo $! > "$PID_DIR/$pid_file"
}

# Les deux modes (microservices locaux vs full container ) partagent les mêmes ports et noms de conteneurs.
for port in 9000 9001 9002 9003 9004; do
  if (echo > /dev/tcp/localhost/"$port") >/dev/null 2>&1; then
    echo "Port $port déjà utilisé : arrêter ZShop avant de changer de mode." >&2
    exit 1
  fi
done

# Vérification que le CDC n'est pas déjà démarré.
cd "$DOCKER_DIR"
if [[ -n "$(docker compose -f "$COMPOSE_FILE" ps --status running -q zshop-cdc)" ]]; then
  echo "Le CDC est déjà démarré : arrêter ZShop avant de relancer." >&2
  exit 1
fi

echo "=== Démarrage PostgreSQL / Zookeeper / Kafka ==="

docker compose -f "$COMPOSE_FILE" up -d --wait --wait-timeout 120 \
  zshop-postgres \
  zshop-zookeeper \
  zshop-kafka

wait_for_port localhost 5432 "PostgreSQL"
wait_for_port localhost 2181 "Zookeeper"
wait_for_port localhost 9092 "Kafka"

echo
echo "=== Démarrage des services Spring Boot ==="

start_service "zshop-order-placement" \
              "order-placement.pid"

start_service "zshop-catalog-management" \
              "catalog-management.pid"

start_service "zshop-checkout-orchestrator" \
              "checkout-orchestrator.pid"

start_service "zshop-payment-processing" \
              "payment-processing.pid"

start_service "zshop-edge" \
              "zshop-edge.pid"


wait_for_readiness 9001 "zshop-catalog-management"
wait_for_readiness 9002 "zshop-checkout-orchestrator"
wait_for_readiness 9003 "zshop-payment-processing"
wait_for_readiness 9004 "zshop-order-placement"
wait_for_readiness 9000 "zshop-edge"

echo
echo "=== Démarrage du CDC ==="

cd "$DOCKER_DIR"
docker compose -f "$COMPOSE_FILE" up -d zshop-cdc

echo
echo "=== ZShop démarré ==="