#!/usr/bin/env bash
set -euo pipefail

# Dragon King — Automated Supabase Project Discovery, Migration & Edge Function Deployment
# Uses SB_PAT from environment/Secrets without ever printing the token.

if [[ -z "${SB_PAT:-}" ]]; then
  echo "ERROR: SB_PAT is not set in environment. Set SB_PAT in Google AI Studio Secrets or shell before running." >&2
  exit 1
fi

export SUPABASE_ACCESS_TOKEN="$SB_PAT"
API_BASE="https://api.supabase.com/v1"

echo "1. Discovering existing Supabase organization and project..."
ORGS_JSON=$(curl -fsSL -H "Authorization: Bearer ${SB_PAT}" "${API_BASE}/organizations")
PROJECTS_JSON=$(curl -fsSL -H "Authorization: Bearer ${SB_PAT}" "${API_BASE}/projects")

PROJECT_INFO=$(python3 - <<'PY' "$ORGS_JSON" "$PROJECTS_JSON"
import json, sys
orgs = json.loads(sys.argv[1])
projects = json.loads(sys.argv[2])
if not orgs or not projects:
    raise SystemExit("No existing Supabase organization or project found.")
org = orgs[0]
proj = projects[0]
print(json.dumps({
    "org_id": org.get("id"),
    "org_name": org.get("name"),
    "project_ref": proj.get("id") or proj.get("ref"),
    "project_name": proj.get("name"),
    "region": proj.get("region"),
}))
PY
)

ORG_NAME=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['org_name'])")
PROJECT_REF=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['project_ref'])")
PROJECT_NAME=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['project_name'])")
SUPABASE_URL="https://${PROJECT_REF}.supabase.co"

echo "Found Organization: ${ORG_NAME}"
echo "Found Project: ${PROJECT_NAME} (ref: ${PROJECT_REF})"

KEYS_JSON=$(curl -fsSL -H "Authorization: Bearer ${SB_PAT}" "${API_BASE}/projects/${PROJECT_REF}/api-keys")
ANON_KEY=$(python3 - <<'PY' "$KEYS_JSON"
import json, sys
keys = json.loads(sys.argv[1])
for k in keys:
    name = (k.get("name") or "").lower()
    if name in ("anon", "publishable"):
        print(k.get("api_key", ""))
        break
PY
)

echo "Retrieved Project URL: ${SUPABASE_URL}"

echo "2. Updating local .env (preserving non-secret build properties)..."
touch .env
python3 - <<'PY' "$SUPABASE_URL" "$ANON_KEY"
import pathlib, sys
url, anon = sys.argv[1], sys.argv[2]
env_path = pathlib.Path(".env")
lines = env_path.read_text().splitlines() if env_path.exists() else []
out = [l for l in lines if not l.startswith("SUPABASE_URL=") and not l.startswith("SUPABASE_ANON_KEY=")]
out.append(f"SUPABASE_URL={url}")
out.append(f"SUPABASE_ANON_KEY={anon}")
env_path.write_text("\n".join(out) + "\n")
PY

echo "3. Linking Supabase CLI and pushing additive SQL migrations (without resetting DB)..."
npx --yes supabase link --project-ref "$PROJECT_REF"
npx --yes supabase db push

echo "4. Deploying all Dragon King Edge Functions..."
FUNCTIONS=(
  "get-player-bootstrap"
  "sync-player-data"
  "get-player-profile"
  "get-player-progression"
  "complete-level"
  "grant-xp"
  "claim-reward"
  "purchase-store-item"
  "perform-royale-spin"
  "claim-pass-reward"
  "claim-event-reward"
  "claim-mail-attachment"
  "get-leaderboard"
  "submit-score"
  "update-player-settings"
  "support-tickets"
  "account-management"
)

for fn in "${FUNCTIONS[@]}"; do
  echo "Deploying edge function: ${fn}"
  npx --yes supabase functions deploy "$fn" --project-ref "$PROJECT_REF"
done

echo "Deployment complete for project ${PROJECT_REF}!"
