#!/usr/bin/env bash
##script créé via prompt chatGPT
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEPLOYMENT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
DOCKER_DIR="$DEPLOYMENT_DIR/docker"
COMPOSE_FILE="$DOCKER_DIR/docker-compose-local.yaml"
PID_DIR="$DEPLOYMENT_DIR/.pids"
ROOT_DIR="$(cd "$DEPLOYMENT_DIR/.." && pwd)"

stop_service() {
  local pid_file="$1"
  local name="$2"

  if [ ! -f "$PID_DIR/$pid_file" ]; then
    echo "$name : aucun PID enregistré."
    return
  fi

  local pid
  pid="$(cat "$PID_DIR/$pid_file")"

  if kill -0 "$pid" 2>/dev/null; then
    echo "Arrêt de $name (PID $pid)..."
    kill "$pid"
    sleep 2
  else
    echo "$name : processus $pid déjà arrêté."
  fi
}

echo "=== Arrêt des services Spring Boot ==="

stop_service "zshop-edge.pid" \
             "Edge"

stop_service "order-placement.pid" \
             "Order Placement"

stop_service "catalog-management.pid" \
             "Catalog Management"

stop_service "checkout-orchestrator.pid" \
             "Checkout Orchestrator"

stop_service "payment-processing.pid" \
             "Payment Processing"

echo
echo "===Suppression des logs bootRun...==="

rm -f "$ROOT_DIR/zshop-order-placement/bootRun.log"
rm -f "$ROOT_DIR/zshop-catalog-management/bootRun.log"
rm -f "$ROOT_DIR/zshop-checkout-orchestrator/bootRun.log"
rm -f "$ROOT_DIR/zshop-payment-processing/bootRun.log"
rm -f "$ROOT_DIR/zshop-edge/bootRun.log"

echo
echo "=== Arrêt des containers Docker et suppression des volumes ==="

cd "$DOCKER_DIR"
docker compose -f "$COMPOSE_FILE" down -v

echo
echo "=== Nettoyage des PID ==="

rm -rf "$PID_DIR"

echo
echo "=== ZShop arrêté ==="