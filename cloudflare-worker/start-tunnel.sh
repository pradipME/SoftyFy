#!/usr/bin/env bash
# Free TryCloudflare setup for SoftyFy.
# Starts the backend tunnel, then pushes the new URL to the Worker so the
# frontend's API_BASE never has to change.
set -euo pipefail

WORKER_URL="${WORKER_URL:?Set WORKER_URL to https://<worker>.<subdomain>.workers.dev}"
WORKER_URL="${WORKER_URL%/}"
SET_ORIGIN_TOKEN="${SET_ORIGIN_TOKEN:?Set a random secret shared with the Worker}"
LOG_FILE="${LOG_FILE:-/tmp/softyfy-tunnel.log}"
BACKEND_URL="${BACKEND_URL:-http://127.0.0.1:5000}"
CLOUDFLARED="${CLOUDFLARED:-cloudflared}"

: > "$LOG_FILE"

"$CLOUDFLARED" tunnel --url "$BACKEND_URL" > >(tee "$LOG_FILE") 2>&1 &
TUNNEL_PID=$!

ORIGIN=""
for _ in $(seq 1 90); do
  ORIGIN="$(grep -oE 'https://[a-zA-Z0-9.-]+\.trycloudflare\.com' "$LOG_FILE" | head -n 1 || true)"
  if [[ -n "$ORIGIN" ]]; then
    curl -fsS --get "$WORKER_URL/__set_origin" \
      --data-urlencode "token=$SET_ORIGIN_TOKEN" \
      --data-urlencode "origin=$ORIGIN" >/dev/null
    echo "Worker origin updated: $ORIGIN"
    break
  fi
  sleep 1
done

if [[ -z "$ORIGIN" ]]; then
  echo "Could not find a trycloudflare.com URL. Check: cat $LOG_FILE" >&2
  kill "$TUNNEL_PID" 2>/dev/null || true
  exit 1
fi

wait "$TUNNEL_PID"
