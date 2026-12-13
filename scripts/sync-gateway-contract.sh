#!/usr/bin/env bash
# Refresh the vendored gateway contract snapshot from hermes-agent (#1374).
# Usage: scripts/sync-gateway-contract.sh [ref]   (default: main)
set -euo pipefail

REF="${1:-main}"
REPO="NousResearch/hermes-agent"
CONTRACT_PATH="apps/shared/src/gateway-contract.openrpc.json"
# REST routes the app calls outside the JSON-RPC contract (Gemini Live voice calls).
ROUTES_PATH="hermes_cli/web_routers/audio.py"
ROUTES_PREFIX="/api/audio/voice-live/"
DEST="$(cd "$(dirname "$0")/.." && pwd)/app/src/test/resources/gateway-contract"

SHA="$(gh api "repos/$REPO/commits/$REF" --jq .sha)"
DATE="$(gh api "repos/$REPO/commits/$SHA" --jq .commit.committer.date)"

mkdir -p "$DEST"
gh api -H "Accept: application/vnd.github.raw" "repos/$REPO/contents/$CONTRACT_PATH?ref=$SHA" > "$DEST/openrpc.json"
jq -e '.methods | length > 0' "$DEST/openrpc.json" > /dev/null

# "METHOD /path" for every FastAPI route under $ROUTES_PREFIX, sorted. No match fails the refresh.
gh api -H "Accept: application/vnd.github.raw" "repos/$REPO/contents/$ROUTES_PATH?ref=$SHA" \
  | LC_ALL=C grep -oE "@router\.(get|post|put|patch|delete)\(\"${ROUTES_PREFIX}[^\"]*\"" \
  | sed -E 's/@router\.([a-z]+)\("([^"]*)"/\1 \2/' \
  | awk '{ print toupper($1) " " $2 }' \
  | LC_ALL=C sort -u > "$DEST/rest-routes.txt"
[[ -s "$DEST/rest-routes.txt" ]]

printf 'repo: %s\nref: %s\nsha: %s\ndate: %s\npath: %s\nroutes: %s\n' \
  "$REPO" "$REF" "$SHA" "${DATE%%T*}" "$CONTRACT_PATH" "$ROUTES_PATH" > "$DEST/SOURCE"
echo "Vendored $REPO@$SHA. Run ./gradlew testDebugUnitTest --tests '*GatewayContractTest' --tests '*GatewayRouteContractTest' --tests '*VoiceLiveRouteContractTest' and review the diff."
